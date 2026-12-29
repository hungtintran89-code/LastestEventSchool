package vn.sgunotice.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.io.IOException;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import vn.sgunotice.crawler.model.ContentState;
import vn.sgunotice.crawler.model.MediaReference;
import vn.sgunotice.crawler.model.SourceKind;
import vn.sgunotice.crawler.model.SourcePost;
import vn.sgunotice.dto.ImportReport;
import vn.sgunotice.entity.AnnouncementEntity;
import vn.sgunotice.entity.AnnouncementRevisionEntity;
import vn.sgunotice.entity.CrawlRunEntity;
import vn.sgunotice.entity.SourceEntity;
import vn.sgunotice.repository.AnnouncementRepository;
import vn.sgunotice.repository.AnnouncementRevisionRepository;
import vn.sgunotice.repository.CrawlRunRepository;
import vn.sgunotice.repository.SourceRepository;

/**
 * Safe, idempotent importer for JSON archives (e.g. experiments/facebook_archive.json).
 *
 * <p>Guarantees:
 *
 * <ul>
 *   <li>Validates the full archive in memory before opening any write transaction.
 *   <li>Dry-run computes exact deltas inside a read-only transaction with zero writes.
 *   <li>Upserts by {@code (source_id, external_id)}, preserves {@code first_seen_at}, archives
 *       previous versions into {@code announcement_revisions}, and never overwrites a readable
 *       caption with a blank/unreadable observation.
 *   <li>Sources stay disabled by default and zero {@code notification_outbox} rows are created.
 * </ul>
 */
@Service
@Profile("!foundation")
public class ArchiveImportService {
  static final long MAX_ARCHIVE_BYTES = 32L * 1024L * 1024L;
  static final int MAX_SOURCES = 500;
  static final int MAX_POSTS = 50_000;
  static final int MAX_URL_LENGTH = 2_048;
  static final int MAX_TITLE_LENGTH = 2_000;
  static final int MAX_CONTENT_LENGTH = 200_000;

  private final JsonMapper jsonMapper;
  private final SourceRepository sourceRepository;
  private final AnnouncementRepository announcementRepository;
  private final AnnouncementRevisionRepository revisionRepository;
  private final CrawlRunRepository crawlRunRepository;
  private final PlatformTransactionManager transactionManager;
  private final Clock clock;
  private final PublicReadCache cache;

  public ArchiveImportService(
      JsonMapper jsonMapper,
      SourceRepository sourceRepository,
      AnnouncementRepository announcementRepository,
      AnnouncementRevisionRepository revisionRepository,
      CrawlRunRepository crawlRunRepository,
      PlatformTransactionManager transactionManager,
      Clock clock,
      PublicReadCache cache) {
    this.jsonMapper = jsonMapper;
    this.sourceRepository = sourceRepository;
    this.announcementRepository = announcementRepository;
    this.revisionRepository = revisionRepository;
    this.crawlRunRepository = crawlRunRepository;
    this.transactionManager = transactionManager;
    this.clock = clock;
    this.cache = cache;
  }

  public ImportReport importFile(Path archivePath, boolean dryRun, Path allowedBaseDir) {
    Path resolved = validateArchivePath(archivePath, allowedBaseDir);
    String rawJson;
    try (var input =
        Files.newInputStream(resolved, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)) {
      byte[] bytes = input.readNBytes((int) MAX_ARCHIVE_BYTES + 1);
      if (bytes.length > MAX_ARCHIVE_BYTES)
        throw new ArchiveImportException("Archive file exceeds byte limit");
      rawJson = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
    } catch (IOException ex) {
      throw new ArchiveImportException("Unable to read archive file", ex);
    }
    return importJson(rawJson, dryRun);
  }

  public ImportReport importJson(String rawJson, boolean dryRun) {
    if (rawJson == null || rawJson.isBlank()) {
      throw new ArchiveImportException("Archive JSON must not be blank");
    }
    if (rawJson.length() > MAX_ARCHIVE_BYTES
        || rawJson.getBytes(StandardCharsets.UTF_8).length > MAX_ARCHIVE_BYTES) {
      throw new ArchiveImportException("Archive JSON exceeds size limit");
    }

    Instant executedAt = clock.instant();
    ParsedArchive parsed = parseAndValidate(rawJson, executedAt);

    TransactionTemplate tx = new TransactionTemplate(transactionManager);
    tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRED);
    tx.setReadOnly(dryRun);
    if (dryRun) tx.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
    return Objects.requireNonNull(tx.execute(status -> executeImport(parsed, dryRun, executedAt)));
  }

  private Path validateArchivePath(Path archivePath, Path allowedBaseDir) {
    if (archivePath == null) {
      throw new ArchiveImportException("Archive path is required");
    }
    String raw = archivePath.toString();
    if (raw.isBlank() || raw.indexOf('\0') >= 0) {
      throw new ArchiveImportException("Invalid archive path");
    }
    Path normalized = archivePath.toAbsolutePath().normalize();
    if (!Files.exists(normalized, LinkOption.NOFOLLOW_LINKS)) {
      throw new ArchiveImportException("Archive file does not exist");
    }
    if (Files.isSymbolicLink(normalized)) {
      throw new ArchiveImportException("Symbolic links are not allowed for archive import");
    }
    if (!Files.isRegularFile(normalized, LinkOption.NOFOLLOW_LINKS)) {
      throw new ArchiveImportException("Archive path must be a regular file");
    }
    Path realFile;
    try {
      realFile = normalized.toRealPath();
      if (allowedBaseDir != null) {
        Path realBase = allowedBaseDir.toAbsolutePath().normalize().toRealPath();
        if (!realFile.startsWith(realBase)) {
          throw new ArchiveImportException("Archive path escapes allowed directory");
        }
      }
      long size = Files.size(realFile);
      if (size <= 0 || size > MAX_ARCHIVE_BYTES) {
        throw new ArchiveImportException("Archive file size is out of allowed bounds");
      }
    } catch (IOException ex) {
      throw new ArchiveImportException("Unable to inspect archive file", ex);
    }
    return realFile;
  }

  private ImportReport executeImport(ParsedArchive archive, boolean dryRun, Instant executedAt) {
    // Serialize CLI imports, including first insertion of a source. The lock is
    // transaction-scoped; a failed import releases it without leaving partial rows.
    if (!dryRun) sourceRepository.acquireArchiveImportLock();
    int sourcesInserted = 0;
    int sourcesUpdated = 0;
    int postsInserted = 0;
    int postsRevised = 0;
    int postsUnchanged = 0;
    int captionsPreserved = 0;

    Map<String, SourceEntity> persistedSources = new LinkedHashMap<>();
    Map<String, Integer> receivedPerSource = new LinkedHashMap<>();
    Map<String, Integer> insertedPerSource = new LinkedHashMap<>();
    Map<String, Integer> revisedPerSource = new LinkedHashMap<>();

    for (ParsedSource src : archive.sources().values()) {
      receivedPerSource.put(src.sourceKey(), 0);
      insertedPerSource.put(src.sourceKey(), 0);
      revisedPerSource.put(src.sourceKey(), 0);

      SourceEntity existing = sourceRepository.findBySourceKey(src.sourceKey()).orElse(null);
      if (existing == null) {
        sourcesInserted++;
        if (!dryRun) {
          SourceEntity created =
              new SourceEntity(
                  UUID.randomUUID(), src.sourceKey(), src.name(), src.kind(), src.url());
          created.recordObservation(src.lastAttemptAt(), src.lastSuccessAt());
          persistedSources.put(src.sourceKey(), sourceRepository.save(created));
        }
      } else {
        if (existing.getKind() != src.kind())
          throw new ArchiveImportException("Existing source kind does not match archive");
        sourcesUpdated++;
        if (!dryRun) {
          existing.updateMetadata(src.name(), src.url());
          existing.recordObservation(src.lastAttemptAt(), src.lastSuccessAt());
          persistedSources.put(src.sourceKey(), sourceRepository.save(existing));
        } else {
          persistedSources.put(src.sourceKey(), existing);
        }
      }
    }

    if (!dryRun) {
      sourceRepository.flush();
    }

    for (ParsedPost post : archive.posts()) {
      receivedPerSource.merge(post.sourceKey(), 1, Integer::sum);
      SourceEntity source = persistedSources.get(post.sourceKey());

      AnnouncementEntity existing =
          source == null
              ? null
              : announcementRepository
                  .findBySourceIdAndExternalId(source.getId(), post.externalId())
                  .orElse(null);

      if (existing == null) {
        postsInserted++;
        insertedPerSource.merge(post.sourceKey(), 1, Integer::sum);
        if (!dryRun) {
          SourcePost normalizedPost =
              new SourcePost(
                  post.externalId(),
                  post.canonicalUrl(),
                  post.title(),
                  post.contentText(),
                  post.contentState(),
                  post.publishedAt(),
                  post.observedAt(),
                  post.mediaReferences());
          String hash =
              ContentHasher.sha256Hex(
                  post.canonicalUrl(),
                  post.title(),
                  post.contentState(),
                  post.contentText(),
                  post.publishedAt(),
                  post.mediaReferences());
          AnnouncementEntity created =
              new AnnouncementEntity(
                  UUID.randomUUID(), source.getId(), normalizedPost, hash, post.firstSeenAt());
          announcementRepository.save(created);
        }
        continue;
      }

      if (post.observedAt().isBefore(existing.getLastSeenAt())) {
        postsUnchanged++;
        continue;
      }
      boolean preserveExistingCaption =
          isReadable(existing.getContentState())
              && (!isReadable(post.contentState())
                  || (existing.getContentState() == ContentState.PRESENT
                      && post.contentState() == ContentState.PARTIAL));
      Instant effectivePublishedAt =
          post.publishedAt() == null ? existing.getPublishedAt() : post.publishedAt();
      List<MediaReference> effectiveMedia =
          post.mediaReferences().isEmpty() ? existing.getMediaReferences() : post.mediaReferences();

      String effectiveTitle =
          preserveExistingCaption && (post.title() == null || post.title().isBlank())
              ? existing.getTitle()
              : post.title();
      String effectiveContent =
          preserveExistingCaption ? existing.getContentText() : post.contentText();
      ContentState effectiveState =
          preserveExistingCaption ? existing.getContentState() : post.contentState();

      if (preserveExistingCaption) {
        captionsPreserved++;
      }

      String incomingHash =
          ContentHasher.sha256Hex(
              post.canonicalUrl(),
              effectiveTitle,
              effectiveState,
              effectiveContent,
              effectivePublishedAt,
              effectiveMedia);

      if (existing.getContentHash().equals(incomingHash)) {
        postsUnchanged++;
        if (!dryRun) {
          existing.touchLastSeen(post.observedAt());
          announcementRepository.save(existing);
        }
      } else {
        postsRevised++;
        revisedPerSource.merge(post.sourceKey(), 1, Integer::sum);
        if (!dryRun) {
          int nextRevision = revisionRepository.findMaxRevisionNo(existing.getId()) + 1;
          AnnouncementRevisionEntity snapshot =
              AnnouncementRevisionEntity.snapshotOf(
                  UUID.randomUUID(), existing, nextRevision, existing.getLastSeenAt());
          revisionRepository.save(snapshot);
          existing.applyRevision(
              post.canonicalUrl(),
              effectiveTitle,
              effectiveContent,
              effectiveState,
              incomingHash,
              effectiveMedia,
              effectivePublishedAt,
              post.observedAt());
          announcementRepository.save(existing);
        }
      }
    }

    if (!dryRun) {
      announcementRepository.flush();
      revisionRepository.flush();
      for (ParsedSource src : archive.sources().values()) {
        SourceEntity persisted = persistedSources.get(src.sourceKey());
        CrawlRunEntity run =
            new CrawlRunEntity(
                UUID.randomUUID(),
                persisted.getId(),
                CrawlRunEntity.Mode.INITIAL_IMPORT,
                src.runStatus(),
                executedAt,
                executedAt,
                receivedPerSource.getOrDefault(src.sourceKey(), 0),
                insertedPerSource.getOrDefault(src.sourceKey(), 0),
                revisedPerSource.getOrDefault(src.sourceKey(), 0),
                src.warningCodes(),
                src.errorCode());
        crawlRunRepository.save(run);
      }
      crawlRunRepository.flush();
    }

    if (!dryRun)
      org.springframework.transaction.support.TransactionSynchronizationManager
          .registerSynchronization(
              new org.springframework.transaction.support.TransactionSynchronization() {
                @Override
                public void afterCommit() {
                  cache.invalidate();
                }
              });
    return new ImportReport(
        dryRun,
        archive.sources().size(),
        sourcesInserted,
        sourcesUpdated,
        archive.posts().size(),
        postsInserted,
        postsRevised,
        postsUnchanged,
        captionsPreserved,
        0,
        executedAt);
  }

  private static boolean isReadable(ContentState state) {
    return state == ContentState.PRESENT || state == ContentState.PARTIAL;
  }

  private ParsedArchive parseAndValidate(String rawJson, Instant fallbackNow) {
    RawArchive raw;
    try {
      raw = jsonMapper.readValue(rawJson, RawArchive.class);
    } catch (JacksonException ex) {
      throw new ArchiveImportException("Malformed archive JSON", ex);
    }
    if (raw == null) {
      throw new ArchiveImportException("Archive JSON cannot be null");
    }
    if (raw.schemaVersion() == null || raw.schemaVersion() != 1) {
      throw new ArchiveImportException("Unsupported archive schema_version");
    }
    if (raw.pages() == null || raw.pages().isEmpty()) {
      throw new ArchiveImportException("Archive must declare at least one source under pages");
    }
    if (raw.pages().size() > MAX_SOURCES) {
      throw new ArchiveImportException("Archive exceeds maximum allowed source count");
    }
    if (raw.posts() == null) {
      throw new ArchiveImportException("Archive must declare posts object");
    }
    if (raw.posts().size() > MAX_POSTS) {
      throw new ArchiveImportException("Archive exceeds maximum allowed post count");
    }

    Instant archiveUpdatedAt = parseOptionalInstant(raw.updatedAt(), "updated_at");
    Instant defaultSeenAt = archiveUpdatedAt != null ? archiveUpdatedAt : fallbackNow;

    Map<String, ParsedSource> sources = new LinkedHashMap<>();
    List<String> sortedPageKeys = new ArrayList<>(raw.pages().keySet());
    sortedPageKeys.sort(Comparator.naturalOrder());

    for (String rawKey : sortedPageKeys) {
      String sourceKey = sanitizeRequiredKey(rawKey, 128, "source key");
      RawPage page = raw.pages().get(rawKey);
      if (page == null) {
        throw new ArchiveImportException("Null page entry for source: " + sourceKey);
      }
      String name = sanitizeRequiredText(page.name(), 300, "page name for " + sourceKey);
      SourceKind kind = parseSourceKind(page.kind());
      URI url = parseHttpsUri(page.url(), "page url for " + sourceKey);
      Instant lastAttempt = parseOptionalInstant(page.lastAttemptAt(), "last_attempt_at");
      Instant lastSuccess = parseOptionalInstant(page.lastSuccessAt(), "last_success_at");
      if (lastSuccess != null && lastAttempt != null && lastAttempt.isBefore(lastSuccess)) {
        lastAttempt = lastSuccess;
      }

      List<String> warningCodes = buildSafeWarningCodes(page);
      CrawlRunEntity.Status runStatus = parseRunStatus(page.lastStatus());
      String errorCode =
          (runStatus == CrawlRunEntity.Status.FAILED || runStatus == CrawlRunEntity.Status.BLOCKED)
              ? "ARCHIVE_SOURCE_ERROR"
              : null;

      sources.put(
          sourceKey,
          new ParsedSource(
              sourceKey,
              name,
              kind,
              url,
              lastAttempt,
              lastSuccess,
              runStatus,
              warningCodes,
              errorCode));
    }

    List<Map.Entry<String, RawPost>> sortedPosts = new ArrayList<>(raw.posts().entrySet());
    sortedPosts.sort(Map.Entry.comparingByKey());

    Set<String> seenPairs = new LinkedHashSet<>();
    List<ParsedPost> posts = new ArrayList<>(sortedPosts.size());

    for (Map.Entry<String, RawPost> entry : sortedPosts) {
      String mapKey = entry.getKey();
      RawPost post = entry.getValue();
      if (post == null) {
        throw new ArchiveImportException("Null post entry for key: " + mapKey);
      }
      RawMetadata meta = post.metadata() != null ? post.metadata() : RawMetadata.EMPTY;

      String sourceKey = resolveSourceKey(mapKey, post.handle());
      if (!sources.containsKey(sourceKey)) {
        throw new ArchiveImportException("Post references undeclared source: " + sourceKey);
      }
      String externalId = resolveExternalId(mapKey, meta.postId());
      String dedupeKey = sourceKey + "\u0000" + externalId;
      if (!seenPairs.add(dedupeKey)) {
        throw new ArchiveImportException(
            "Duplicate external_id in archive for source " + sourceKey + ": " + externalId);
      }

      URI canonicalUrl = parseHttpsUri(post.link(), "post link for " + mapKey);
      String title = sanitizeOptionalTitle(post.title());
      String normalizedContent = normalizeContent(post.context());
      if (normalizedContent.length() > MAX_CONTENT_LENGTH) {
        throw new ArchiveImportException("Post content exceeds size limit for " + mapKey);
      }

      ContentState contentState =
          resolveContentState(normalizedContent, meta.contentStatus(), meta.explicitlyTruncated());
      String storedContent =
          (contentState == ContentState.NO_CAPTION || contentState == ContentState.UNAVAILABLE)
              ? ""
              : normalizedContent;

      Instant publishedAt = parseOptionalInstant(meta.publishedAt(), "published_at");
      Instant firstSeenAt = parseOptionalInstant(post.firstSeenAt(), "first_seen_at");
      if (firstSeenAt == null) {
        firstSeenAt = defaultSeenAt;
      }
      Instant observedAt = parseOptionalInstant(post.lastSeenAt(), "last_seen_at");
      if (observedAt == null || observedAt.isBefore(firstSeenAt)) {
        observedAt = firstSeenAt;
      }

      List<MediaReference> media = parseMedia(canonicalUrl, meta);

      posts.add(
          new ParsedPost(
              sourceKey,
              externalId,
              canonicalUrl,
              title,
              storedContent,
              contentState,
              publishedAt,
              firstSeenAt,
              observedAt,
              media));
    }

    return new ParsedArchive(sources, posts);
  }

  private static String resolveSourceKey(String mapKey, String handle) {
    if (handle != null && !handle.isBlank()) {
      return sanitizeRequiredKey(handle, 128, "post handle");
    }
    if (mapKey != null) {
      int sep = mapKey.indexOf(':');
      if (sep > 0) {
        return sanitizeRequiredKey(mapKey.substring(0, sep), 128, "post map key source");
      }
    }
    throw new ArchiveImportException("Missing handle/source key for post: " + mapKey);
  }

  private static String resolveExternalId(String mapKey, String metadataPostId) {
    if (metadataPostId != null && !metadataPostId.isBlank()) {
      return sanitizeRequiredKey(metadataPostId, 256, "post_id");
    }
    if (mapKey != null) {
      int sep = mapKey.indexOf(':');
      if (sep > 0 && sep + 1 < mapKey.length()) {
        return sanitizeRequiredKey(mapKey.substring(sep + 1), 256, "post map key external_id");
      }
    }
    throw new ArchiveImportException("Missing external post_id for post: " + mapKey);
  }

  private static String sanitizeRequiredKey(String value, int maxLength, String fieldName) {
    if (value == null || value.isBlank()) {
      throw new ArchiveImportException("Missing " + fieldName);
    }
    String trimmed = value.trim();
    if (trimmed.chars().anyMatch(ch -> ch < 0x20 || ch == 0x7f) || trimmed.length() > maxLength) {
      throw new ArchiveImportException("Invalid " + fieldName);
    }
    return trimmed;
  }

  private static String sanitizeRequiredText(String value, int maxLength, String fieldName) {
    if (value == null || value.isBlank()) {
      throw new ArchiveImportException("Missing " + fieldName);
    }
    String cleaned = value.replace("\u0000", "").trim();
    if (cleaned.isEmpty() || cleaned.length() > maxLength) {
      throw new ArchiveImportException("Invalid " + fieldName);
    }
    return cleaned;
  }

  private static String sanitizeOptionalTitle(String value) {
    if (value == null) {
      return null;
    }
    String cleaned = value.replace("\u0000", "").replace("\r\n", "\n").replace('\r', '\n').trim();
    if (cleaned.isEmpty()) {
      return null;
    }
    if (cleaned.length() > MAX_TITLE_LENGTH) {
      throw new ArchiveImportException("Post title exceeds size limit");
    }
    return cleaned;
  }

  private static String normalizeContent(String value) {
    if (value == null) {
      return "";
    }
    return value.replace("\u0000", "").replace("\r\n", "\n").replace('\r', '\n');
  }

  private static URI parseHttpsUri(String value, String fieldName) {
    if (value == null || value.isBlank() || value.length() > MAX_URL_LENGTH) {
      throw new ArchiveImportException("Invalid URL in " + fieldName);
    }
    String trimmed = value.trim();
    if (trimmed.indexOf('\0') >= 0 || trimmed.chars().anyMatch(ch -> ch <= 0x20 || ch == 0x7f)) {
      throw new ArchiveImportException("Control or whitespace characters in " + fieldName);
    }
    URI uri;
    try {
      uri = URI.create(trimmed);
      SourcePost.requireHttps(uri);
    } catch (IllegalArgumentException ex) {
      throw new ArchiveImportException(
          "Rejected non-HTTPS or credentialed URL in " + fieldName, ex);
    }
    if (uri.getRawAuthority() == null || uri.getRawAuthority().contains("@")) {
      throw new ArchiveImportException("Rejected credentialed authority in " + fieldName);
    }
    return uri;
  }

  private static SourceKind parseSourceKind(String value) {
    if (value == null || value.isBlank()) {
      return SourceKind.FACEBOOK_PAGE;
    }
    try {
      return SourceKind.valueOf(value.trim().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException ex) {
      throw new ArchiveImportException("Unknown source kind: " + value, ex);
    }
  }

  private static CrawlRunEntity.Status parseRunStatus(String value) {
    if (value == null || value.isBlank()) {
      return CrawlRunEntity.Status.PARTIAL;
    }
    return switch (value.trim().toLowerCase(Locale.ROOT)) {
      case "ok", "success" -> CrawlRunEntity.Status.SUCCESS;
      case "partial", "warning" -> CrawlRunEntity.Status.PARTIAL;
      case "blocked" -> CrawlRunEntity.Status.BLOCKED;
      case "error", "failed" -> CrawlRunEntity.Status.FAILED;
      default -> CrawlRunEntity.Status.PARTIAL;
    };
  }

  private static List<String> buildSafeWarningCodes(RawPage page) {
    Set<String> codes = new LinkedHashSet<>();
    if (page.lastStatus() == null
        || !Set.of("ok", "success", "partial", "warning", "blocked", "error", "failed")
            .contains(page.lastStatus().trim().toLowerCase(Locale.ROOT)))
      codes.add("ARCHIVE_STATUS_UNKNOWN");
    if (page.warningCodes() != null) {
      for (String raw : page.warningCodes()) {
        if (raw != null && raw.matches("[A-Z0-9_]{1,64}")) {
          codes.add(raw);
        }
      }
    }
    if (page.sourceWarningCount() != null && page.sourceWarningCount() > 0) {
      codes.add("SOURCE_WARNING");
    }
    if ("unverified_public_window_only".equalsIgnoreCase(page.newestCoverage())) {
      codes.add("PUBLIC_WINDOW_UNVERIFIED");
    }
    return List.copyOf(codes);
  }

  private static ContentState resolveContentState(
      String content, String contentStatus, Boolean explicitlyTruncated) {
    boolean hasText = !content.isBlank();
    if (hasText) {
      if (Boolean.TRUE.equals(explicitlyTruncated) || "partial".equalsIgnoreCase(contentStatus)) {
        return ContentState.PARTIAL;
      }
      return ContentState.PRESENT;
    }
    if (contentStatus != null) {
      String lower = contentStatus.trim().toLowerCase(Locale.ROOT);
      if (lower.equals("no_caption") || lower.contains("without_caption")) {
        return ContentState.NO_CAPTION;
      }
    }
    return ContentState.UNAVAILABLE;
  }

  private static Instant parseOptionalInstant(String value, String fieldName) {
    if (value == null || value.isBlank()) {
      return null;
    }
    String trimmed = value.trim();
    try {
      return Instant.parse(trimmed);
    } catch (DateTimeParseException ignored) {
      try {
        return OffsetDateTime.parse(trimmed).toInstant();
      } catch (DateTimeParseException ex) {
        throw new ArchiveImportException("Invalid ISO-8601 timestamp in " + fieldName, ex);
      }
    }
  }

  private static List<MediaReference> parseMedia(URI postCanonicalUrl, RawMetadata meta) {
    if (meta.mediaReferences() != null && !meta.mediaReferences().isEmpty()) {
      List<MediaReference> refs = new ArrayList<>();
      for (RawMediaReference ref : meta.mediaReferences()) {
        if (ref == null) {
          throw new ArchiveImportException("Null media_reference entry");
        }
        URI mediaUrl = parseHttpsUri(ref.url(), "media_reference url");
        MediaReference.Kind kind = parseMediaKind(ref.kind());
        String alt = ref.altText() == null ? null : ref.altText().replace("\u0000", "").trim();
        refs.add(new MediaReference(mediaUrl, kind, alt == null || alt.isEmpty() ? null : alt));
      }
      return List.copyOf(refs);
    }
    if (meta.mediaTypes() == null || meta.mediaTypes().isEmpty()) {
      return List.of();
    }
    Set<MediaReference.Kind> seenKinds = new LinkedHashSet<>();
    List<MediaReference> refs = new ArrayList<>();
    for (String type : meta.mediaTypes()) {
      if (type == null || type.isBlank()) {
        continue;
      }
      MediaReference.Kind kind = parseMediaKind(type);
      if (seenKinds.add(kind)) {
        refs.add(new MediaReference(postCanonicalUrl, kind, type.trim().toLowerCase(Locale.ROOT)));
      }
    }
    return List.copyOf(refs);
  }

  private static MediaReference.Kind parseMediaKind(String raw) {
    if (raw == null || raw.isBlank()) {
      throw new ArchiveImportException("Missing media kind");
    }
    return switch (raw.trim().toLowerCase(Locale.ROOT)) {
      case "photo", "image" -> MediaReference.Kind.IMAGE;
      case "video" -> MediaReference.Kind.VIDEO;
      case "pdf" -> MediaReference.Kind.PDF;
      case "link" -> MediaReference.Kind.LINK;
      default -> throw new ArchiveImportException("Unsupported media kind: " + raw);
    };
  }

  private record ParsedArchive(Map<String, ParsedSource> sources, List<ParsedPost> posts) {}

  private record ParsedSource(
      String sourceKey,
      String name,
      SourceKind kind,
      URI url,
      Instant lastAttemptAt,
      Instant lastSuccessAt,
      CrawlRunEntity.Status runStatus,
      List<String> warningCodes,
      String errorCode) {}

  private record ParsedPost(
      String sourceKey,
      String externalId,
      URI canonicalUrl,
      String title,
      String contentText,
      ContentState contentState,
      Instant publishedAt,
      Instant firstSeenAt,
      Instant observedAt,
      List<MediaReference> mediaReferences) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  private record RawArchive(
      @JsonProperty("schema_version") Integer schemaVersion,
      @JsonProperty("updated_at") String updatedAt,
      Map<String, RawPage> pages,
      Map<String, RawPost> posts) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  private record RawPage(
      String name,
      String url,
      String kind,
      @JsonProperty("last_attempt_at") String lastAttemptAt,
      @JsonProperty("last_success_at") String lastSuccessAt,
      @JsonProperty("last_status") String lastStatus,
      @JsonProperty("source_warning_count") Integer sourceWarningCount,
      @JsonProperty("newest_coverage") String newestCoverage,
      @JsonProperty("warning_codes") List<String> warningCodes) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  private record RawPost(
      String link,
      String title,
      String context,
      String handle,
      @JsonProperty("first_seen_at") String firstSeenAt,
      @JsonProperty("last_seen_at") String lastSeenAt,
      RawMetadata metadata) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  private record RawMetadata(
      @JsonProperty("post_id") String postId,
      @JsonProperty("published_at") String publishedAt,
      @JsonProperty("content_status") String contentStatus,
      @JsonProperty("media_types") List<String> mediaTypes,
      @JsonProperty("media_references") List<RawMediaReference> mediaReferences,
      @JsonProperty("explicitly_truncated") Boolean explicitlyTruncated) {
    static final RawMetadata EMPTY = new RawMetadata(null, null, null, null, null, null);
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  private record RawMediaReference(String url, String kind, String altText) {}
}
