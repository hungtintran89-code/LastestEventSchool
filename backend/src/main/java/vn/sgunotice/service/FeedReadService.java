package vn.sgunotice.service;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.sgunotice.dto.AnnouncementView;
import vn.sgunotice.dto.FeedPage;
import vn.sgunotice.entity.AnnouncementEntity;
import vn.sgunotice.entity.SourceEntity;
import vn.sgunotice.repository.AnnouncementRepository;
import vn.sgunotice.repository.SourceRepository;

@Service
@Profile("!foundation")
public class FeedReadService {
  public static final int DEFAULT_LIMIT = 20;
  public static final int MIN_LIMIT = 1;
  public static final int MAX_LIMIT = 100;
  private static final URI INVALID_REQUEST_TYPE =
      URI.create("https://sgunotice.invalid/problems/invalid-request");

  private final AnnouncementRepository announcementRepository;
  private final SourceRepository sourceRepository;
  private final CursorCodec cursorCodec;
  private final Clock clock;
  private final FacultyReadService faculties;

  public FeedReadService(
      AnnouncementRepository announcementRepository,
      SourceRepository sourceRepository,
      CursorCodec cursorCodec,
      Clock clock,
      FacultyReadService faculties) {
    this.announcementRepository = announcementRepository;
    this.sourceRepository = sourceRepository;
    this.cursorCodec = cursorCodec;
    this.clock = clock;
    this.faculties = faculties;
  }

  @Transactional(readOnly = true)
  public FeedPage listAnnouncements(Integer requestedLimit, UUID sourceId, String rawCursor) {
    return listAnnouncements(requestedLimit, sourceId, List.of(), false, rawCursor);
  }

  @Transactional(readOnly = true)
  public FeedPage listAnnouncements(
      Integer requestedLimit, UUID sourceId, UUID facultyId, String rawCursor) {
    return listAnnouncements(
        requestedLimit,
        sourceId,
        facultyId == null ? List.of() : List.of(facultyId),
        false,
        rawCursor);
  }

  @Transactional(readOnly = true)
  public FeedPage listAnnouncements(
      Integer requestedLimit,
      UUID sourceId,
      List<UUID> facultyIds,
      boolean commonOnly,
      String rawCursor) {
    return listAnnouncements(requestedLimit, sourceId, facultyIds, commonOnly, false, rawCursor);
  }

  @Transactional(readOnly = true)
  public FeedPage listAnnouncements(
      Integer requestedLimit,
      UUID sourceId,
      List<UUID> facultyIds,
      boolean commonOnly,
      boolean drlOnly,
      String rawCursor) {
    return listAnnouncements(
        requestedLimit, sourceId, facultyIds, commonOnly, true, drlOnly, rawCursor);
  }

  @Transactional(readOnly = true)
  public FeedPage listAnnouncements(
      Integer requestedLimit,
      UUID sourceId,
      List<UUID> facultyIds,
      boolean commonOnly,
      boolean includeCommon,
      boolean drlOnly,
      String rawCursor) {
    int limit = requestedLimit == null ? DEFAULT_LIMIT : requestedLimit;
    if (limit < MIN_LIMIT || limit > MAX_LIMIT) {
      throw new InvalidRequestException(
          "INVALID_LIMIT",
          INVALID_REQUEST_TYPE,
          "Invalid limit",
          "Parameter 'limit' must be an integer between 1 and 100.");
    }

    List<UUID> normalizedFaculties =
        facultyIds == null
            ? List.of()
            : facultyIds.stream().filter(Objects::nonNull).distinct().sorted().toList();
    if (commonOnly && !normalizedFaculties.isEmpty()) {
      throw new InvalidRequestException(
          "CONFLICTING_FACULTY_FILTER",
          INVALID_REQUEST_TYPE,
          "Conflicting faculty filter",
          "Do not combine commonOnly with facultyIds.");
    }
    if (!includeCommon && (commonOnly || normalizedFaculties.isEmpty())) {
      throw new InvalidRequestException(
          "CONFLICTING_FACULTY_FILTER",
          INVALID_REQUEST_TYPE,
          "Conflicting faculty filter",
          "includeCommon=false requires at least one facultyId/facultyIds without commonOnly.");
    }

    faculties.requireAllExist(normalizedFaculties);
    CursorCodec.FeedCursor cursor =
        rawCursor == null
            ? null
            : cursorCodec.decode(
                rawCursor, sourceId, normalizedFaculties, commonOnly, drlOnly, includeCommon);
    Instant snapshotAt =
        cursor != null ? cursor.snapshotAt() : clock.instant().truncatedTo(ChronoUnit.MICROS);

    int fetchSize = limit + 1;
    List<AnnouncementEntity> fetched =
        drlOnly
            ? announcementRepository.findDrlPage(
                sourceId,
                snapshotAt,
                commonOnly,
                includeCommon,
                !normalizedFaculties.isEmpty(),
                normalizedFaculties.isEmpty() ? List.of(new UUID(0, 0)) : normalizedFaculties,
                cursor != null,
                cursor == null ? snapshotAt : cursor.displayTime(),
                cursor == null ? new UUID(0, 0) : cursor.id(),
                fetchSize)
            : queryRows(
                sourceId,
                normalizedFaculties,
                commonOnly,
                includeCommon,
                snapshotAt,
                cursor,
                fetchSize);

    boolean hasMore = fetched.size() > limit;
    List<AnnouncementEntity> pageRows = hasMore ? fetched.subList(0, limit) : fetched;

    Map<UUID, SourceEntity> sourcesById = loadSources(pageRows);
    List<AnnouncementView> items = new ArrayList<>(pageRows.size());
    for (AnnouncementEntity row : pageRows) {
      SourceEntity source = sourcesById.get(row.getSourceId());
      if (source == null) {
        throw new IllegalStateException("Announcement references missing source: " + row.getId());
      }
      items.add(toView(row, source));
    }

    String nextCursor = null;
    if (hasMore && !pageRows.isEmpty()) {
      AnnouncementEntity last = pageRows.getLast();
      nextCursor =
          cursorCodec.encode(
              new CursorCodec.FeedCursor(
                  snapshotAt,
                  last.displayTime(),
                  last.getId(),
                  sourceId,
                  normalizedFaculties,
                  commonOnly,
                  drlOnly,
                  includeCommon));
    }

    return new FeedPage(items, nextCursor, snapshotAt);
  }

  private List<AnnouncementEntity> queryRows(
      UUID sourceId,
      List<UUID> facultyIds,
      boolean commonOnly,
      boolean includeCommon,
      Instant snapshotAt,
      CursorCodec.FeedCursor cursor,
      int fetchSize) {
    if (commonOnly) {
      return cursor == null
          ? announcementRepository.findFirstVisiblePageCommonOnly(sourceId, snapshotAt, fetchSize)
          : announcementRepository.findNextVisiblePageCommonOnly(
              sourceId, snapshotAt, cursor.displayTime(), cursor.id(), fetchSize);
    }
    if (!facultyIds.isEmpty()) {
      if (!includeCommon) {
        return cursor == null
            ? announcementRepository.findFirstVisiblePageByFacultiesOnly(
                facultyIds, sourceId, snapshotAt, fetchSize)
            : announcementRepository.findNextVisiblePageByFacultiesOnly(
                facultyIds, sourceId, snapshotAt, cursor.displayTime(), cursor.id(), fetchSize);
      }
      return cursor == null
          ? announcementRepository.findFirstVisiblePageByFaculties(
              facultyIds, sourceId, snapshotAt, fetchSize)
          : announcementRepository.findNextVisiblePageByFaculties(
              facultyIds, sourceId, snapshotAt, cursor.displayTime(), cursor.id(), fetchSize);
    }
    if (sourceId == null) {
      return cursor == null
          ? announcementRepository.findFirstVisiblePage(snapshotAt, fetchSize)
          : announcementRepository.findNextVisiblePage(
              snapshotAt, cursor.displayTime(), cursor.id(), fetchSize);
    }
    return cursor == null
        ? announcementRepository.findFirstVisiblePageBySource(sourceId, snapshotAt, fetchSize)
        : announcementRepository.findNextVisiblePageBySource(
            sourceId, snapshotAt, cursor.displayTime(), cursor.id(), fetchSize);
  }

  private Map<UUID, SourceEntity> loadSources(List<AnnouncementEntity> rows) {
    if (rows.isEmpty()) {
      return Map.of();
    }
    Set<UUID> ids = new LinkedHashSet<>();
    for (AnnouncementEntity row : rows) {
      ids.add(row.getSourceId());
    }
    return sourceRepository.findAllById(ids).stream()
        .collect(Collectors.toMap(SourceEntity::getId, Function.identity()));
  }

  private static AnnouncementView toView(AnnouncementEntity row, SourceEntity source) {
    Instant publishedAt = row.getPublishedAt();
    Instant firstSeenAt = row.getFirstSeenAt();
    Instant displayTime = publishedAt != null ? publishedAt : firstSeenAt;
    AnnouncementView.DateBasis dateBasis =
        publishedAt != null
            ? AnnouncementView.DateBasis.PUBLISHED
            : AnnouncementView.DateBasis.FIRST_SEEN;
    String label =
        ExcerptBuilder.buildLabel(row.getTitle(), row.getContentText(), row.getContentState());
    String excerpt = ExcerptBuilder.buildExcerpt(row.getContentText(), row.getContentState());
    return new AnnouncementView(
        row.getId(),
        source.getId(),
        source.getName(),
        source.getKind(),
        label,
        excerpt,
        row.getCanonicalUrl(),
        publishedAt,
        firstSeenAt,
        displayTime,
        dateBasis,
        row.getContentState(),
        row.getPublicationPrecision(),
        row.getHasDrl(),
        row.getDrlStatus());
  }
}
