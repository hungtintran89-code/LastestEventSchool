package vn.sgunotice.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.sgunotice.config.AppProperties;
import vn.sgunotice.dto.SourceView;
import vn.sgunotice.entity.CrawlRunEntity;
import vn.sgunotice.entity.SourceEntity;
import vn.sgunotice.repository.CrawlRunRepository;
import vn.sgunotice.repository.SourceRepository;

@Service
@Profile("!foundation")
public class SourceStatusService {
  private static final Pattern SAFE_WARNING_CODE = Pattern.compile("^[A-Z0-9_]{1,64}$");

  private final SourceRepository sourceRepository;
  private final CrawlRunRepository crawlRunRepository;
  private final AppProperties properties;
  private final Clock clock;
  private final FacultyReadService faculties;

  public SourceStatusService(
      SourceRepository sourceRepository,
      CrawlRunRepository crawlRunRepository,
      AppProperties properties,
      Clock clock,
      FacultyReadService faculties) {
    this.sourceRepository = sourceRepository;
    this.crawlRunRepository = crawlRunRepository;
    this.properties = properties;
    this.clock = clock;
    this.faculties = faculties;
  }

  @Transactional(readOnly = true)
  public List<SourceView> listSources() {
    return listSources(List.of(), false);
  }

  @Transactional(readOnly = true)
  public List<SourceView> listSources(UUID facultyId) {
    return listSources(facultyId == null ? List.of() : List.of(facultyId), false);
  }

  @Transactional(readOnly = true)
  public List<SourceView> listSources(List<UUID> facultyIds, boolean commonOnly) {
    return listSources(facultyIds, commonOnly, true);
  }

  @Transactional(readOnly = true)
  public List<SourceView> listSources(
      List<UUID> facultyIds, boolean commonOnly, boolean includeCommon) {
    List<UUID> normalized =
        facultyIds == null
            ? List.of()
            : facultyIds.stream().filter(Objects::nonNull).distinct().sorted().toList();
    faculties.requireAllExist(normalized);
    List<SourceEntity> sources;
    if (commonOnly) {
      sources = sourceRepository.findCommonOnly();
    } else if (!normalized.isEmpty()) {
      sources =
          includeCommon
              ? sourceRepository.findForFaculties(normalized)
              : sourceRepository.findForFacultiesOnly(normalized);
    } else {
      sources = sourceRepository.findAllByOrderByNameAscIdAsc();
    }
    if (sources.isEmpty()) {
      return List.of();
    }
    Map<UUID, CrawlRunEntity> latestRuns =
        crawlRunRepository.findLatestRunPerSource().stream()
            .collect(Collectors.toMap(CrawlRunEntity::getSourceId, Function.identity()));

    Instant now = clock.instant();
    Duration staleAfter = properties.sources().staleAfter();
    return sources.stream()
        .map(source -> toView(source, latestRuns.get(source.getId()), now, staleAfter))
        .toList();
  }

  private static SourceView toView(
      SourceEntity source, CrawlRunEntity latestRun, Instant now, Duration staleAfter) {
    List<String> warningCodes =
        latestRun == null
            ? List.of()
            : latestRun.getWarningCodes().stream()
                .filter(code -> code != null && SAFE_WARNING_CODE.matcher(code).matches())
                .distinct()
                .toList();

    Instant lastAttemptAt = source.getLastAttemptAt();
    if (lastAttemptAt == null
        && latestRun != null
        && latestRun.getMode() != CrawlRunEntity.Mode.INITIAL_IMPORT) {
      lastAttemptAt = latestRun.getStartedAt();
    }
    Instant lastSuccessAt = source.getLastSuccessAt();
    if (lastSuccessAt == null
        && latestRun != null
        && latestRun.getMode() != CrawlRunEntity.Mode.INITIAL_IMPORT
        && (latestRun.getStatus() == CrawlRunEntity.Status.SUCCESS
            || latestRun.getStatus() == CrawlRunEntity.Status.PARTIAL)) {
      lastSuccessAt = latestRun.getFinishedAt();
    }

    boolean stale = lastSuccessAt == null || lastSuccessAt.isBefore(now.minus(staleAfter));
    SourceView.Status status =
        resolveStatus(source, latestRun, lastAttemptAt, lastSuccessAt, warningCodes);

    return new SourceView(
        source.getId(),
        source.getName(),
        source.getKind(),
        source.getUrl(),
        status,
        stale,
        lastAttemptAt,
        lastSuccessAt,
        warningCodes);
  }

  private static SourceView.Status resolveStatus(
      SourceEntity source,
      CrawlRunEntity latestRun,
      Instant lastAttemptAt,
      Instant lastSuccessAt,
      List<String> warningCodes) {
    if (!source.isEnabled()) {
      return SourceView.Status.DISABLED;
    }
    if (latestRun == null && lastAttemptAt == null && lastSuccessAt == null) {
      return SourceView.Status.NEVER_FETCHED;
    }
    if (latestRun != null) {
      return switch (latestRun.getStatus()) {
        case FAILED, BLOCKED -> SourceView.Status.ERROR;
        case PARTIAL -> SourceView.Status.WARNING;
        case SUCCESS ->
            lastSuccessAt != null && warningCodes.isEmpty()
                ? SourceView.Status.OK
                : SourceView.Status.WARNING;
        case RUNNING ->
            lastSuccessAt != null ? SourceView.Status.OK : SourceView.Status.NEVER_FETCHED;
      };
    }
    return lastSuccessAt != null ? SourceView.Status.OK : SourceView.Status.ERROR;
  }
}
