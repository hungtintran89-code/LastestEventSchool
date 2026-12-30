package vn.sgunotice.service;

import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import vn.sgunotice.dto.*;

@Service
@Profile("!foundation")
public class PublicQueryService {
  private final PublicReadCache cache;
  private final FeedReadService feed;
  private final SourceStatusService sources;
  private final FacultyReadService faculties;

  public PublicQueryService(
      PublicReadCache cache,
      FeedReadService feed,
      SourceStatusService sources,
      FacultyReadService faculties) {
    this.cache = cache;
    this.feed = feed;
    this.sources = sources;
    this.faculties = faculties;
  }

  public FeedPage feed(Integer limit, UUID source, UUID faculty, String cursor) {
    return feed(limit, source, faculty == null ? List.of() : List.of(faculty), false, cursor);
  }

  public FeedPage feed(
      Integer limit, UUID source, List<UUID> facultyIds, boolean commonOnly, String cursor) {
    return feed(limit, source, facultyIds, commonOnly, false, cursor);
  }

  public FeedPage feed(
      Integer limit,
      UUID source,
      List<UUID> facultyIds,
      boolean commonOnly,
      boolean drlOnly,
      String cursor) {
    return feed(limit, source, facultyIds, commonOnly, true, drlOnly, cursor);
  }

  public FeedPage feed(
      Integer limit,
      UUID source,
      List<UUID> facultyIds,
      boolean commonOnly,
      boolean includeCommon,
      boolean drlOnly,
      String cursor) {
    List<UUID> sorted =
        facultyIds == null
            ? List.of()
            : facultyIds.stream().filter(Objects::nonNull).distinct().sorted().toList();
    return cache.get(
        "feed:drl2:"
            + limit
            + ":"
            + source
            + ":"
            + commonOnly
            + ":"
            + includeCommon
            + ":"
            + sorted
            + ":"
            + drlOnly
            + ":"
            + cursor,
        FeedPage.class,
        () ->
            feed.listAnnouncements(
                limit, source, sorted, commonOnly, includeCommon, drlOnly, cursor));
  }

  public List<SourceView> sources(UUID faculty) {
    return sources(faculty == null ? List.of() : List.of(faculty), false, true);
  }

  public List<SourceView> sources(List<UUID> facultyIds, boolean commonOnly) {
    return sources(facultyIds, commonOnly, true);
  }

  public List<SourceView> sources(
      List<UUID> facultyIds, boolean commonOnly, boolean includeCommon) {
    List<UUID> sorted =
        facultyIds == null
            ? List.of()
            : facultyIds.stream().filter(Objects::nonNull).distinct().sorted().toList();
    return List.of(
        cache.get(
            "sources2:" + commonOnly + ":" + includeCommon + ":" + sorted,
            SourceView[].class,
            () ->
                sources.listSources(sorted, commonOnly, includeCommon).toArray(SourceView[]::new)));
  }

  public List<FacultyView> faculties() {
    return List.of(
        cache.get(
            "faculties",
            FacultyView[].class,
            () -> faculties.listFaculties().toArray(FacultyView[]::new)));
  }
}
