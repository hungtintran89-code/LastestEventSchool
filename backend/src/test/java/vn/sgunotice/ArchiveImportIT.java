package vn.sgunotice;

import static org.assertj.core.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import vn.sgunotice.crawler.model.ContentState;
import vn.sgunotice.dto.ImportReport;
import vn.sgunotice.entity.AnnouncementEntity;
import vn.sgunotice.entity.AnnouncementRevisionEntity;
import vn.sgunotice.entity.SourceEntity;
import vn.sgunotice.repository.AnnouncementRepository;
import vn.sgunotice.repository.AnnouncementRevisionRepository;
import vn.sgunotice.repository.CrawlRunRepository;
import vn.sgunotice.repository.SourceRepository;
import vn.sgunotice.service.ArchiveImportException;
import vn.sgunotice.service.ArchiveImportService;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("data")
class ArchiveImportIT {
  @Autowired ArchiveImportService importService;
  @Autowired SourceRepository sourceRepository;
  @Autowired AnnouncementRepository announcementRepository;
  @Autowired AnnouncementRevisionRepository revisionRepository;
  @Autowired CrawlRunRepository crawlRunRepository;
  @Autowired JdbcTemplate jdbc;

  @BeforeEach
  void cleanTables() {
    jdbc.execute(
        "TRUNCATE TABLE processed_sync_batches, sync_cycle_posts, admin_audit_events, notification_outbox, notification_policies, source_checkpoints, "
            + "crawl_runs, announcement_revisions, announcements, source_faculties, sources, faculties CASCADE");
  }

  private static String sampleArchive(
      String caption, String contentStatus, String lastSeenAt, String link) {
    return """
    {
      "schema_version": 1,
      "updated_at": "%s",
      "pages": {
        "SyntheticPage": {
          "name": "Synthetic Faculty Page",
          "url": "https://example.invalid/SyntheticPage",
          "last_attempt_at": "%s",
          "last_success_at": "%s",
          "last_status": "ok",
          "source_warning_count": 1,
          "newest_coverage": "unverified_public_window_only"
        }
      },
      "posts": {
        "SyntheticPage:post-001": {
          "link": "%s",
          "context": "%s",
          "handle": "SyntheticPage",
          "first_seen_at": "2026-12-28T05:00:00Z",
          "last_seen_at": "%s",
          "metadata": {
            "post_id": "post-001",
            "published_at": "2026-12-28T04:00:00Z",
            "content_status": "%s",
            "media_types": ["photo"]
          }
        }
      }
    }
    """
        .formatted(lastSeenAt, lastSeenAt, lastSeenAt, link, caption, lastSeenAt, contentStatus);
  }

  @Test
  void dryRunComputesExactCountsWithoutWritingAnythingToDatabase() {
    String json =
        sampleArchive(
            "Initial synthetic announcement",
            "provided",
            "2026-12-28T06:00:00Z",
            "https://example.invalid/posts/1");

    ImportReport dry = importService.importJson(json, true);
    assertThat(dry.dryRun()).isTrue();
    assertThat(dry.sourcesReceived()).isEqualTo(1);
    assertThat(dry.sourcesInserted()).isEqualTo(1);
    assertThat(dry.postsReceived()).isEqualTo(1);
    assertThat(dry.postsInserted()).isEqualTo(1);
    assertThat(dry.outboxRowsCreated()).isZero();

    assertThat(sourceRepository.count()).isZero();
    assertThat(announcementRepository.count()).isZero();
    assertThat(revisionRepository.count()).isZero();
    assertThat(crawlRunRepository.count()).isZero();
    assertThat(jdbc.queryForObject("select count(*) from notification_outbox", Integer.class))
        .isZero();
  }

  @Test
  void olderArchiveCannotReplaceANewerCaption() {
    importService.importJson(
        sampleArchive(
            "Newer complete caption",
            "provided",
            "2026-12-28T08:00:00Z",
            "https://example.invalid/posts/1"),
        false);
    importService.importJson(
        sampleArchive(
            "Old caption", "provided", "2026-12-28T06:00:00Z", "https://example.invalid/posts/1"),
        false);
    assertThat(announcementRepository.findAll().getFirst().getContentText())
        .isEqualTo("Newer complete caption");
    assertThat(revisionRepository.count()).isZero();
  }

  @Test
  void concurrentImportsSerializeEvenWhenTheSourceDoesNotExistYet() throws Exception {
    String archive =
        sampleArchive(
            "Concurrent full caption",
            "provided",
            "2026-12-28T08:00:00Z",
            "https://example.invalid/posts/1");
    var gate = new CountDownLatch(1);
    try (var pool = Executors.newFixedThreadPool(2)) {
      var a =
          pool.submit(() -> {
            gate.await();
            return importService.importJson(archive, false);
          });
      var b =
          pool.submit(() -> {
            gate.await();
            return importService.importJson(archive, false);
          });
      gate.countDown();
      assertThat(
              a.get(30, TimeUnit.SECONDS).postsInserted()
                  + b.get(30, TimeUnit.SECONDS).postsInserted())
          .isEqualTo(1);
    }
    assertThat(sourceRepository.count()).isEqualTo(1);
    assertThat(announcementRepository.count()).isEqualTo(1);
    assertThat(revisionRepository.count()).isZero();
  }

  @Test
  void existingSourceCannotSilentlyChangeKind() {
    String first =
        sampleArchive(
            "Caption", "provided", "2026-12-28T08:00:00Z", "https://example.invalid/posts/1");
    importService.importJson(first, false);
    assertThatThrownBy(() ->
            importService.importJson(
                first.replace("\"name\":", "\"kind\":\"WEBSITE\",\"name\":"), false))
        .isInstanceOf(ArchiveImportException.class);
    assertThat(sourceRepository.findAll().getFirst().getKind())
        .isEqualTo(vn.sgunotice.crawler.model.SourceKind.FACEBOOK_PAGE);
  }

  @Test
  void missingDateInLaterObservationDoesNotEraseKnownPublishedDate() {
    String first =
        sampleArchive(
            "Full caption", "provided", "2026-12-28T06:00:00Z", "https://example.invalid/posts/1");
    importService.importJson(first, false);
    String later =
        sampleArchive(
                "Full caption",
                "provided",
                "2026-12-28T07:00:00Z",
                "https://example.invalid/posts/1")
            .replace("\"published_at\": \"2026-12-28T04:00:00Z\"", "\"published_at\": null");
    importService.importJson(later, false);
    assertThat(announcementRepository.findAll().getFirst().getPublishedAt())
        .isEqualTo(Instant.parse("2026-12-28T04:00:00Z"));
    assertThat(revisionRepository.count()).isZero();
  }

  @Test
  void truncatedLaterCaptionCannotReplaceCompleteCaption() {
    importService.importJson(
        sampleArchive(
            "A complete caption with important deadline",
            "provided",
            "2026-12-28T06:00:00Z",
            "https://example.invalid/posts/1"),
        false);
    String partial =
        sampleArchive(
                "A complete caption",
                "provided",
                "2026-12-28T07:00:00Z",
                "https://example.invalid/posts/1")
            .replace("\"media_types\":", "\"explicitly_truncated\": true, \"media_types\":");
    importService.importJson(partial, false);
    assertThat(announcementRepository.findAll().getFirst().getContentText())
        .isEqualTo("A complete caption with important deadline");
    assertThat(announcementRepository.findAll().getFirst().getContentState())
        .isEqualTo(ContentState.PRESENT);
  }

  @Test
  void importRejectsSymlinkedParentEscapingAllowedBase(@TempDir Path root) throws Exception {
    Path allowed = Files.createDirectory(root.resolve("allowed"));
    Path outside = Files.createDirectory(root.resolve("outside"));
    Files.writeString(
        outside.resolve("archive.json"),
        sampleArchive(
            "Outside", "provided", "2026-12-28T06:00:00Z", "https://example.invalid/posts/1"));
    Files.createSymbolicLink(allowed.resolve("link"), outside);
    assertThatThrownBy(
            () -> importService.importFile(allowed.resolve("link/archive.json"), false, allowed))
        .isInstanceOf(ArchiveImportException.class);
    assertThat(announcementRepository.count()).isZero();
  }

  @Test
  void realFacebookArchiveImports48PostsIdempotentlyWithoutCreatingOutboxRows() {
    Path archivePath = resolveRealArchivePath();
    assertThat(archivePath).as("Real experiments/facebook_archive.json fixture").exists();

    ImportReport dry = importService.importFile(archivePath, true, archivePath.getParent());
    assertThat(dry.dryRun()).isTrue();
    assertThat(dry.sourcesReceived()).isEqualTo(2);
    assertThat(dry.sourcesInserted()).isEqualTo(2);
    assertThat(dry.postsReceived()).isEqualTo(48);
    assertThat(dry.postsInserted()).isEqualTo(48);
    assertThat(announcementRepository.count()).isZero();

    ImportReport first = importService.importFile(archivePath, false, archivePath.getParent());
    assertThat(first.dryRun()).isFalse();
    assertThat(first.sourcesInserted()).isEqualTo(2);
    assertThat(first.postsInserted()).isEqualTo(48);
    assertThat(first.postsRevised()).isZero();
    assertThat(first.outboxRowsCreated()).isZero();

    List<SourceEntity> savedSources = sourceRepository.findAllByOrderByNameAscIdAsc();
    assertThat(savedSources).hasSize(2);
    assertThat(savedSources).allSatisfy(s -> assertThat(s.isEnabled()).isFalse());

    List<AnnouncementEntity> savedPosts = announcementRepository.findAll();
    assertThat(savedPosts).hasSize(48);
    assertThat(savedPosts.stream().filter(p -> p.getContentState() == ContentState.PRESENT).count())
        .isEqualTo(43);
    assertThat(
            savedPosts.stream().filter(p -> p.getContentState() == ContentState.NO_CAPTION).count())
        .isEqualTo(5);
    assertThat(
            savedPosts.stream()
                .filter(p -> p.getContentState() == ContentState.NO_CAPTION)
                .allMatch(p -> p.getContentText().isEmpty()))
        .isTrue();
    assertThat(revisionRepository.count()).isZero();
    assertThat(crawlRunRepository.count()).isEqualTo(2);
    assertThat(jdbc.queryForObject("select count(*) from notification_outbox", Integer.class))
        .isZero();
    assertThat(
            jdbc.queryForObject(
                "select count(*) from notification_policies where enabled", Integer.class))
        .isZero();

    ImportReport second = importService.importFile(archivePath, false, archivePath.getParent());
    assertThat(second.sourcesInserted()).isZero();
    assertThat(second.sourcesUpdated()).isEqualTo(2);
    assertThat(second.postsInserted()).isZero();
    assertThat(second.postsRevised()).isZero();
    assertThat(second.postsUnchanged()).isEqualTo(48);
    assertThat(announcementRepository.count()).isEqualTo(48);
    assertThat(revisionRepository.count()).isZero();
    assertThat(jdbc.queryForObject("select count(*) from notification_outbox", Integer.class))
        .isZero();
  }

  @Test
  void editedContentPreservesRevisionHistoryAndKeepsFirstSeenAt() {
    String v1 =
        sampleArchive(
            "Original caption v1",
            "provided",
            "2026-12-28T06:00:00Z",
            "https://example.invalid/posts/1");
    String v2 =
        sampleArchive(
            "Updated caption v2",
            "provided",
            "2026-12-28T07:00:00Z",
            "https://example.invalid/posts/1");
    String v3 =
        sampleArchive(
            "Updated caption v3",
            "provided",
            "2026-12-28T08:00:00Z",
            "https://example.invalid/posts/1");

    importService.importJson(v1, false);
    AnnouncementEntity afterV1 = announcementRepository.findAll().getFirst();
    Instant initialFirstSeen = afterV1.getFirstSeenAt();

    ImportReport r2 = importService.importJson(v2, false);
    assertThat(r2.postsInserted()).isZero();
    assertThat(r2.postsRevised()).isEqualTo(1);
    assertThat(r2.postsUnchanged()).isZero();

    ImportReport r3 = importService.importJson(v3, false);
    assertThat(r3.postsRevised()).isEqualTo(1);

    AnnouncementEntity current = announcementRepository.findById(afterV1.getId()).orElseThrow();
    assertThat(current.getContentText()).isEqualTo("Updated caption v3");
    assertThat(current.getFirstSeenAt()).isEqualTo(initialFirstSeen);
    assertThat(current.getLastSeenAt()).isEqualTo(Instant.parse("2026-12-28T08:00:00Z"));

    List<AnnouncementRevisionEntity> revisions =
        revisionRepository.findByAnnouncementIdOrderByRevisionNoAsc(current.getId());
    assertThat(revisions).hasSize(2);
    assertThat(revisions.get(0).getRevisionNo()).isEqualTo(1);
    assertThat(revisions.get(0).getContentText()).isEqualTo("Original caption v1");
    assertThat(revisions.get(1).getRevisionNo()).isEqualTo(2);
    assertThat(revisions.get(1).getContentText()).isEqualTo("Updated caption v2");
  }

  @Test
  void emptyCaptionObservationDoesNotOverwriteExistingReadableCaption() {
    String good =
        sampleArchive(
            "Readable original caption",
            "provided",
            "2026-12-28T06:00:00Z",
            "https://example.invalid/posts/1");
    String degraded =
        sampleArchive(
            "",
            "photo_without_caption_in_response",
            "2026-12-28T09:00:00Z",
            "https://example.invalid/posts/1");

    importService.importJson(good, false);
    ImportReport second = importService.importJson(degraded, false);

    assertThat(second.captionsPreserved()).isEqualTo(1);
    assertThat(second.postsUnchanged()).isEqualTo(1);
    assertThat(second.postsRevised()).isZero();

    AnnouncementEntity stored = announcementRepository.findAll().getFirst();
    assertThat(stored.getContentState()).isEqualTo(ContentState.PRESENT);
    assertThat(stored.getContentText()).isEqualTo("Readable original caption");
    assertThat(stored.getLastSeenAt()).isEqualTo(Instant.parse("2026-12-28T09:00:00Z"));
    assertThat(revisionRepository.count()).isZero();
  }

  @Test
  void malformedOrUnsafeArchiveInputsAreRejectedWithoutPartialWrites(@TempDir Path tempDir)
      throws Exception {
    List<String> invalidPayloads =
        List.of(
            "{not valid json",
            "{\"schema_version\": 99, \"pages\": {}, \"posts\": {}}",
            sampleArchive(
                "Bad HTTP url", "provided", "2026-12-28T06:00:00Z", "http://example.invalid/1"),
            sampleArchive("Bad JS url", "provided", "2026-12-28T06:00:00Z", "javascript:alert(1)"),
            sampleArchive(
                "Credentialed URL",
                "provided",
                "2026-12-28T06:00:00Z",
                "https://user:pass@example.invalid/1"));

    for (String payload : invalidPayloads) {
      assertThatThrownBy(() -> importService.importJson(payload, false))
          .isInstanceOf(ArchiveImportException.class);
    }

    Path allowed = tempDir.resolve("allowed");
    Files.createDirectories(allowed);
    Path outside = tempDir.resolve("outside.json");
    Files.writeString(
        outside,
        sampleArchive(
            "Outside file", "provided", "2026-12-28T06:00:00Z", "https://example.invalid/1"));

    assertThatThrownBy(() -> importService.importFile(outside, false, allowed))
        .isInstanceOf(ArchiveImportException.class)
        .hasMessageContaining("escapes");

    assertThat(sourceRepository.count()).isZero();
    assertThat(announcementRepository.count()).isZero();
  }

  private static Path resolveRealArchivePath() {
    String envPath = System.getenv("ARCHIVE_FIXTURE_PATH");
    if (envPath != null && !envPath.isBlank()) {
      return Path.of(envPath);
    }
    Path candidate = Path.of("experiments/facebook_archive.json");
    if (Files.isRegularFile(candidate)) {
      return candidate;
    }
    return Path.of("../experiments/facebook_archive.json");
  }
}
