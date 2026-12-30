package vn.sgunotice;

import static org.assertj.core.api.Assertions.*;

import java.net.URI;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.*;
import tools.jackson.databind.json.JsonMapper;
import vn.sgunotice.crawler.model.*;
import vn.sgunotice.crawler.spi.*;
import vn.sgunotice.dto.*;
import vn.sgunotice.repository.*;
import vn.sgunotice.service.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("data")
@Import(SyncTestConfiguration.class)
class SyncEngineIT {
  static final Path SPOOL = Path.of("/tmp/m05-spool-" + UUID.randomUUID());

  @DynamicPropertySource
  static void props(DynamicPropertyRegistry r) {
    r.add("app.sync.spool-dir", () -> SPOOL.toString());
    r.add("app.sync.max-batches", () -> "6");
  }

  @Autowired SyncService sync;
  @Autowired SourceAdminService admin;
  @Autowired SyncStore store;
  @Autowired SyncDataRepository data;
  @Autowired SyncSpool spool;
  @Autowired JdbcTemplate jdbc;
  @Autowired JsonMapper json;
  @Autowired SyncTestConfiguration.FakeGateway fake;
  @Autowired SyncTestConfiguration.MutableClock clock;

  @BeforeEach
  void clean() throws Exception {
    jdbc.execute("DROP TRIGGER IF EXISTS fail_sync ON announcements");
    jdbc.execute("DROP FUNCTION IF EXISTS fail_sync()");
    jdbc.execute(
        "TRUNCATE processed_sync_batches,sync_cycle_posts,admin_audit_events,notification_outbox,notification_policies,source_checkpoints,crawl_runs,announcement_revisions,announcements,source_faculties,sources,faculties CASCADE");
    Files.createDirectories(SPOOL);
    try (var files = Files.list(SPOOL)) {
      for (var p : files.toList()) Files.delete(p);
    }
    fake.reset();
    clock.advance();
  }

  @AfterAll
  static void removeSpool() throws Exception {
    if (Files.exists(SPOOL)) {
      try (var files = Files.list(SPOOL)) {
        for (var p : files.toList()) Files.delete(p);
      }
      Files.delete(SPOOL);
    }
  }

  SourceConfiguration source() {
    var s =
        admin.create(
            new AdminSourceInput(
                "Test Page",
                SourceKind.FACEBOOK_PAGE,
                URI.create("https://www.facebook.com/TestUniversity"),
                true,
                List.of()),
            "test-admin");
    return admin.enabled(s.id(), true, s.version(), "test-admin");
  }

  void bootstrap(UUID id) {
    fake.fetch = c -> fake.page(10, 5, null);
    assertThat(sync.run(id, false).inserted()).isEqualTo(6);
  }

  long posts() {
    return jdbc.queryForObject("SELECT count(*) FROM announcements", Long.class);
  }

  @Test
  void bootstrapBuildsTwoKnownGroupsForAnUncertainWindowAndKeepsBatchExtras() {
    var s = source();
    fake.fetch =
        c -> {
          int top = c == null ? 12 : Integer.parseInt(c);
          List<SourcePost> rows = new ArrayList<>();
          for (int i = top; i > top - 3; i--) {
            var p = fake.post(i);
            rows.add(
                new SourcePost(
                    p.externalId(),
                    p.originalUrl(),
                    null,
                    p.content(),
                    p.contentState(),
                    null,
                    p.observedAt(),
                    p.media()));
          }
          return new SourcePage(
              rows, Integer.toString(top - 3), SourcePage.Boundary.MORE, List.of());
        };
    var first = sync.run(s.id(), false);
    assertThat(first.status()).isEqualTo("SUCCESS");
    assertThat(first.inserted()).isEqualTo(12);
    assertThat(fake.calls).hasValue(4);
    fake.calls.set(0);
    var next = sync.run(s.id(), false);
    assertThat(next.status()).isEqualTo("SUCCESS");
    assertThat(next.inserted()).isZero();
    assertThat(fake.calls).hasValue(4);
    assertThat(next.warningCodes()).contains("ORDER_UNCERTAIN");
  }

  @Test
  void clockAdvancingDuringFetchKeepsSourceTimestampConstraintValid() {
    var s = source();
    var started = clock.instant();
    fake.fetch =
        c -> {
          clock.now = clock.now.plusSeconds(2);
          return fake.page(6, 1, null);
        };
    assertThat(sync.run(s.id(), false).status()).isEqualTo("SUCCESS");
    var times =
        jdbc.queryForMap("SELECT last_attempt_at,last_success_at FROM sources WHERE id=?", s.id());
    assertThat(times.get("last_attempt_at")).isEqualTo(times.get("last_success_at"));
    assertThat(((java.sql.Timestamp) times.get("last_success_at")).toInstant()).isAfter(started);
    // Slight backward clock skew on a subsequent run must not violate V2 timestamp checks.
    fake.fetch = c -> fake.page(6, 1, null);
    clock.now = ((java.sql.Timestamp) times.get("last_success_at")).toInstant().minusSeconds(1);
    assertThat(sync.run(s.id(), false).status()).isEqualTo("SUCCESS");
    var afterSkew =
        jdbc.queryForMap("SELECT last_attempt_at,last_success_at FROM sources WHERE id=?", s.id());
    assertThat(afterSkew.get("last_attempt_at")).isEqualTo(times.get("last_success_at"));
    assertThat(afterSkew.get("last_success_at")).isEqualTo(times.get("last_success_at"));
  }

  @Test
  void corruptSpoolForAnotherSourceIsIsolatedAndSymlinksAreRejected() throws Exception {
    UUID other = UUID.randomUUID();
    Path corrupt = SPOOL.resolve(other + "_123-" + UUID.randomUUID() + ".json");
    Files.writeString(corrupt, "incomplete JSON");
    var s = source();
    fake.fetch = c -> fake.page(6, 1, null);
    assertThat(sync.run(s.id(), false).status()).isEqualTo("SUCCESS");
    assertThatThrownBy(() -> spool.pending(other)).hasMessage("SPOOL_IO_ERROR");
    Files.delete(corrupt);
    Path link = SPOOL.resolve(UUID.randomUUID() + ".tmp");
    Files.createSymbolicLink(link, SPOOL.getParent());
    try {
      assertThatThrownBy(() -> spool.pending(s.id())).hasMessage("SPOOL_UNSAFE_ENTRY");
    } finally {
      Files.delete(link);
    }
  }

  @Test
  void spoolIdentityMismatchStopsBeforeAnyNewFetch() {
    var s = source();
    UUID run;
    try (var session = store.acquire(s.id())) {
      run = session.transaction(j -> data.begin(j, s.id(), clock.instant(), false, null));
    }
    spool.write(
        new SyncSpool.Batch(
            1,
            UUID.randomUUID(),
            s.id(),
            run,
            run,
            "different-page",
            null,
            clock.instant(),
            fake.page(2, 1, null)));
    assertThatThrownBy(() -> sync.run(s.id(), false)).hasMessage("SPOOL_SOURCE_MISMATCH");
    assertThat(fake.calls).hasValue(0);
    assertThat(posts()).isZero();
  }

  @Test
  void initialSixAreRetainedAndRepeatedRunHasZeroNewPosts() {
    var s = source();
    bootstrap(s.id());
    assertThat(posts()).isEqualTo(6);
    var again = sync.run(s.id(), false);
    assertThat(again.status()).isEqualTo("SUCCESS");
    assertThat(again.inserted()).isZero();
    assertThat(again.revised()).isZero();
    assertThat(jdbc.queryForObject("SELECT count(*) FROM notification_outbox", Integer.class))
        .isZero();
    assertThat(admin.checkpoint(s.id()))
        .containsEntry("bootstrapped", true)
        .containsEntry("needs_recovery", false);
  }

  @Test
  void twoNewAndProviderGroupsOfThreeKeepAllExtras() {
    var s = source();
    bootstrap(s.id());
    fake.calls.set(0);
    fake.fetch = c -> c == null ? fake.page(12, 10, "second") : fake.page(9, 7, "unread");
    var r = sync.run(s.id(), false);
    assertThat(r.inserted()).isEqualTo(2);
    assertThat(r.received()).isEqualTo(6);
    assertThat(r.status()).isEqualTo("SUCCESS");
    assertThat(fake.calls).hasValue(2);
    assertThat(posts()).isEqualTo(8);
  }

  @Test
  void sevenNewReadThroughUntilK0InsteadOfStoppingAfterFive() {
    var s = source();
    bootstrap(s.id());
    fake.fetch =
        c ->
            c == null
                ? fake.page(17, 15, "b")
                : c.equals("b") ? fake.page(14, 12, "c") : fake.page(11, 8, "d");
    var r = sync.run(s.id(), false);
    assertThat(r.status()).isEqualTo("SUCCESS");
    assertThat(r.inserted()).isEqualTo(7);
    assertThat(posts()).isEqualTo(13);
  }

  @Test
  void networkFailureKeepsBatchAndSameBaselineAcrossAConstructedRestart() {
    var s = source();
    bootstrap(s.id());
    fake.fetch =
        c -> {
          if (c == null) return fake.page(17, 15, "b");
          throw new SourceAccessException(SourceAccessException.Code.TIMEOUT);
        };
    var failed = sync.run(s.id(), false);
    assertThat(failed.status()).isEqualTo("PARTIAL");
    assertThat(failed.inserted()).isEqualTo(3);
    assertThat(failed.needsRecovery()).isTrue();
    assertThatThrownBy(() -> sync.run(s.id(), false))
        .isInstanceOf(OperationException.class)
        .hasMessage("SOURCE_COOLDOWN");
    clock.advance();
    // Keep the cursor unexpired for this recovery test, even though the fake clock advanced.
    jdbc.update(
        "UPDATE source_checkpoints SET cursor_expires_at=?",
        java.sql.Timestamp.from(clock.instant().plusSeconds(600)));
    fake.fetch = c -> c.equals("b") ? fake.page(14, 12, "c") : fake.page(11, 8, "d");
    var restarted =
        new SyncService(
            store,
            data,
            fake,
            spool,
            new vn.sgunotice.config.SyncProperties(
                false, SPOOL.toString(), 6, 20, 10, null, null, null, 0, null),
            clock,
            json,
            new PublicReadCache(
                new vn.sgunotice.config.CacheProperties(false, null, 0, null, 0, 0), json));
    var r = restarted.run(s.id(), false);
    assertThat(r.inserted()).isEqualTo(4);
    assertThat(r.status()).isEqualTo("SUCCESS");
    assertThat(posts()).isEqualTo(13);
  }

  @Test
  void expiredCursorRestartsAtHeadButDoesNotPromoteNewlyInsertedIdsIntoK0() {
    var s = source();
    bootstrap(s.id());
    fake.fetch =
        c -> {
          if (c == null) return fake.page(17, 15, "expired");
          throw new SourceAccessException(SourceAccessException.Code.TIMEOUT);
        };
    sync.run(s.id(), false);
    clock.advance();
    fake.fetch =
        c ->
            c == null
                ? fake.page(17, 15, "b")
                : c.equals("b") ? fake.page(14, 12, "c") : fake.page(11, 8, null);
    var r = sync.run(s.id(), false);
    assertThat(r.inserted()).isEqualTo(4);
    assertThat(posts()).isEqualTo(13);
    assertThat(r.status()).isEqualTo("SUCCESS");
  }

  @Test
  void databaseBatchRollbackLeavesDurableSpoolAndReplayIsIdempotent() throws Exception {
    var s = source();
    fake.fetch = c -> fake.page(10, 5, null);
    jdbc.execute(
        "CREATE FUNCTION fail_sync() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'synthetic storage failure'; END $$");
    jdbc.execute(
        "CREATE TRIGGER fail_sync BEFORE INSERT ON announcements FOR EACH ROW EXECUTE FUNCTION fail_sync()");
    assertThatThrownBy(() -> sync.run(s.id(), false))
        .isInstanceOf(org.springframework.dao.DataAccessException.class);
    assertThat(posts()).isZero();
    assertThat(spool.pending(s.id())).hasSize(1);
    jdbc.execute("DROP TRIGGER fail_sync ON announcements");
    jdbc.execute("DROP FUNCTION fail_sync()");
    var result = sync.run(s.id(), false);
    assertThat(result.status()).isEqualTo("SUCCESS");
    assertThat(posts()).isEqualTo(6);
    assertThat(spool.pending(s.id())).isEmpty();
    assertThat(sync.run(s.id(), false).inserted()).isZero();
  }

  @Test
  void crashAfterCommitBeforeSpoolRemovalUsesMarkerWithoutRegressingCheckpoint() {
    var s = source();
    UUID run, cycle;
    SyncSpool.Pending pending;
    try (var session = store.acquire(s.id())) {
      run = session.transaction(j -> data.begin(j, s.id(), clock.instant(), false, null));
      cycle = run;
      pending =
          spool.write(
              new SyncSpool.Batch(
                  1,
                  UUID.randomUUID(),
                  s.id(),
                  cycle,
                  run,
                  SyncSpool.identity(s),
                  null,
                  clock.instant(),
                  fake.page(2, 1, null)));
      UUID batch = pending.batch().id();
      session.transaction(j -> {
        j.update(
            "INSERT INTO processed_sync_batches(id,source_id,cycle_id) VALUES(?,?,?)",
            batch,
            s.id(),
            cycle);
        return null;
      });
    }
    fake.fetch = c -> fake.page(2, 1, null);
    assertThat(sync.run(s.id(), false).inserted()).isEqualTo(2);
    assertThat(spool.pending(s.id())).isEmpty();
  }

  @Test
  void advisoryLockBlocksSameSourceAndImporterButNotAnotherSource() throws Exception {
    var s = source();
    try (var a = store.acquire(s.id())) {
      assertThat(a).isNotNull();
      assertThat(store.acquire(s.id())).isNull();
      assertThat(jdbc.queryForObject("SELECT pg_try_advisory_xact_lock(60949,1)", Boolean.class))
          .isFalse();
      try (var b = store.acquire(UUID.randomUUID())) {
        assertThat(b).isNotNull();
      }
    }
    try (var again = store.acquire(s.id())) {
      assertThat(again).isNotNull();
    }
  }

  @Test
  void actualParallelAttemptCannotStartASecondFetch() throws Exception {
    var s = source();
    CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
    fake.fetch =
        c -> {
          entered.countDown();
          try {
            if (!release.await(10, TimeUnit.SECONDS)) throw new AssertionError("Test timeout");
          } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError(e);
          }
          return fake.page(2, 1, null);
        };
    try (var worker = Executors.newSingleThreadExecutor()) {
      Future<SyncReport> run = worker.submit(() -> sync.run(s.id(), false));
      assertThat(entered.await(10, TimeUnit.SECONDS)).isTrue();
      try {
        assertThatThrownBy(() -> sync.run(s.id(), false))
            .isInstanceOf(OperationException.class)
            .hasMessage("SOURCE_BUSY");
      } finally {
        release.countDown();
      }
      assertThat(run.get(10, TimeUnit.SECONDS).status()).isEqualTo("SUCCESS");
      assertThat(fake.calls).hasValue(1);
    }
  }

  @Test
  void droppedLockConnectionCannotWriteAndServerReleasesItsLock() {
    var s = source();
    try (var session = store.acquire(s.id())) {
      int pid = session.jdbc().queryForObject("SELECT pg_backend_pid()", Integer.class);
      jdbc.queryForObject("SELECT pg_terminate_backend(?)", Boolean.class, pid);
      assertThatThrownBy(() ->
              session.transaction(j -> {
                j.update("UPDATE sources SET name='Should not persist' WHERE id=?", s.id());
                return null;
              }))
          .isInstanceOf(org.springframework.dao.DataAccessException.class);
    }
    assertThat(store.source(s.id()).name()).isEqualTo("Test Page");
    try (var next = store.acquire(s.id())) {
      assertThat(next).isNotNull();
    }
  }

  @Test
  void cursorLoopIsPartialWithRecoveryAndBoundedRequests() {
    var s = source();
    bootstrap(s.id());
    fake.calls.set(0);
    fake.fetch = c -> fake.page(30, 28, "loop");
    var r = sync.run(s.id(), false);
    assertThat(r.status()).isEqualTo("PARTIAL");
    assertThat(r.errorCode()).isEqualTo("CURSOR_LOOP");
    assertThat(fake.calls).hasValue(2);
    assertThat(r.inserted()).isEqualTo(3);
  }

  @Test
  void batchBudgetRetainsEveryPostAndRecoveryCursor() {
    var s = source();
    bootstrap(s.id());
    fake.calls.set(0);
    fake.fetch =
        c -> {
          int n = c == null ? 100 : Integer.parseInt(c);
          return fake.page(n, n - 2, Integer.toString(n - 3));
        };
    var r = sync.run(s.id(), false);
    assertThat(r.received()).isEqualTo(18);
    assertThat(r.inserted()).isEqualTo(18);
    assertThat(r.status()).isEqualTo("PARTIAL");
    assertThat(r.errorCode()).isEqualTo("BUDGET_EXHAUSTED");
    assertThat(fake.calls).hasValue(6);
  }

  @Test
  void blockedSourceBacksOffAndDoesNotDeleteExistingPosts() {
    var s = source();
    bootstrap(s.id());
    fake.fetch =
        c -> {
          throw new SourceAccessException(SourceAccessException.Code.RATE_LIMITED);
        };
    var r = sync.run(s.id(), false);
    assertThat(r.status()).isEqualTo("BLOCKED");
    assertThat(posts()).isEqualTo(6);
    assertThat(sync.due()).doesNotContain(s.id());
    assertThat(admin.checkpoint(s.id()).get("next_attempt_at").toString()).isNotBlank();
  }

  @Test
  void dayPrecisionAndMissingCaptionPreserveReadableDataAndRevision() {
    var s = source();
    var original = fake.post(9);
    fake.fetch =
        c -> new SourcePage(List.of(original), null, SourcePage.Boundary.END_REPORTED, List.of());
    sync.run(s.id(), false);
    clock.advance();
    var day =
        new SourcePost(
            original.externalId(),
            original.originalUrl(),
            null,
            "Revised caption",
            ContentState.PRESENT,
            Instant.parse("2026-12-21T00:00:00Z"),
            clock.instant(),
            List.of(),
            PublicationPrecision.DAY);
    // Known SECOND is retained against coarser DAY; a separate new DAY row keeps DAY precision.
    var newDay =
        new SourcePost(
            "day-row",
            URI.create("https://ctsv.sgu.edu.vn/notice"),
            "Notice",
            "Only calendar date",
            ContentState.PRESENT,
            day.publishedAt(),
            clock.instant(),
            List.of(),
            PublicationPrecision.DAY);
    fake.fetch =
        c ->
            new SourcePage(List.of(day, newDay), null, SourcePage.Boundary.END_REPORTED, List.of());
    var r = sync.run(s.id(), false);
    assertThat(r.revised()).isEqualTo(1);
    assertThat(
            jdbc.queryForObject(
                "SELECT publication_precision FROM announcements WHERE external_id='day-row'",
                String.class))
        .isEqualTo("DAY");
    assertThat(jdbc.queryForObject("SELECT count(*) FROM announcement_revisions", Integer.class))
        .isEqualTo(1);
    clock.advance();
    var missing =
        new SourcePost(
            day.externalId(),
            day.originalUrl(),
            null,
            "",
            ContentState.UNAVAILABLE,
            null,
            clock.instant(),
            List.of());
    fake.fetch =
        c -> new SourcePage(List.of(missing), null, SourcePage.Boundary.END_REPORTED, List.of());
    assertThat(sync.run(s.id(), false).revised()).isZero();
    assertThat(
            jdbc.queryForObject(
                "SELECT content_text FROM announcements WHERE external_id=?",
                String.class,
                day.externalId()))
        .isEqualTo("Revised caption");
  }

  @Test
  void sourceRegistryIsDynamicScopedIdempotentAndRejectsUnsafeLinks() {
    var faculty = admin.faculty(null, "cntt", "Information Technology", "tester");
    assertThat(admin.faculty(null, "cntt", "Information Technology", "tester").id())
        .isEqualTo(faculty.id());
    var i =
        new AdminSourceInput(
            "Faculty Page",
            SourceKind.FACEBOOK_PAGE,
            URI.create("https://www.facebook.com/AdditionalFaculty"),
            false,
            List.of(faculty.id()));
    var a = admin.create(i, "tester");
    assertThat(a.enabled()).isFalse();
    assertThat(a.facultyIds()).containsExactly(faculty.id());
    assertThat(admin.create(i, "tester").id()).isEqualTo(a.id());
    assertThat(admin.enabled(a.id(), true, a.version(), "tester").enabled()).isTrue();
    assertThatThrownBy(() -> admin.enabled(a.id(), false, a.version(), "tester"))
        .hasMessage("STALE_CONFIGURATION");
    for (String url :
        List.of(
            "http://127.0.0.1/",
            "https://www.facebook.com/groups/123",
            "https://evil.invalid/",
            "https://daotao.sgu.edu.vn/"))
      assertThatThrownBy(() ->
              admin.preview(
                  new AdminSourceInput(
                      "Unsafe", SourceKind.WEBSITE, URI.create(url), true, List.of())))
          .isInstanceOf(OperationException.class);
    assertThat(admin.checkpoint(a.id())).doesNotContainKeys("resume_cursor", "scan_state");
  }

  @Test
  void importedUnscopedSourceCanBeInspectedButCannotBeEnabledUntilScoped() {
    UUID id = UUID.randomUUID();
    jdbc.update(
        "INSERT INTO sources(id,source_key,name,kind,url) VALUES(?,?,?,'FACEBOOK_PAGE',?)",
        id,
        "legacy-page",
        "Imported Page",
        "https://www.facebook.com/LegacySchoolPage");
    var input =
        new AdminSourceInput(
            "Imported Page",
            SourceKind.FACEBOOK_PAGE,
            URI.create("https://www.facebook.com/LegacySchoolPage"),
            false,
            List.of());
    assertThat(admin.preview(input).posts()).isNotEmpty();
    assertThatThrownBy(() -> admin.create(input, "tester")).hasMessage("INVALID_SOURCE_AUDIENCE");
    var validated = admin.validateExisting(id, "tester");
    assertThat(validated.validatedAt()).isNotNull();
    assertThatThrownBy(() -> admin.enabled(id, true, validated.version(), "tester"))
        .hasMessage("SOURCE_WITHOUT_AUDIENCE");
    var scoped =
        admin.update(
            id,
            new AdminSourceInput(input.name(), input.kind(), input.url(), true, List.of()),
            validated.version(),
            "tester");
    assertThat(admin.enabled(id, true, scoped.version(), "tester").enabled()).isTrue();
  }

  @Test
  void pluginAndGraphQlPostsAtSameTimestampDeduplicateAndUpgradeInPlaceWithoutDuplicates() {
    var s = source();
    Instant postTime = Instant.parse("2026-12-29T19:45:55Z");
    Instant olderTime = Instant.parse("2026-12-29T19:30:00Z");

    // Sync 1: Page Plugin captures post while GraphQL omits it, plus one normal GraphQL post
    fake.fetch =
        c ->
            new SourcePage(
                List.of(
                    new SourcePost(
                        "plugin-" + postTime.getEpochSecond(),
                        URI.create("https://www.facebook.com/photo/?fbid=1834784288651894"),
                        null,
                        "Streamer tỷ phú nửa đêm cầu cứu Anthropic cấp thêm quota Claude",
                        ContentState.PRESENT,
                        postTime,
                        clock.instant(),
                        List.of()),
                    new SourcePost(
                        "1834886905308299",
                        URI.create(
                            "https://www.facebook.com/TestUniversity/posts/1834886905308299"),
                        null,
                        "Bài GraphQL bình thường đã có numeric ID chuẩn",
                        ContentState.PRESENT,
                        olderTime,
                        clock.instant(),
                        List.of())),
                null,
                SourcePage.Boundary.END_REPORTED,
                List.of());
    var run1 = sync.run(s.id(), false);
    assertThat(run1.status()).isEqualTo("SUCCESS");
    assertThat(run1.inserted()).isEqualTo(2);
    assertThat(posts()).isEqualTo(2);

    // Sync 2: GraphQL later returns numeric ID for the plugin post, AND plugin re-reports the
    // existing GraphQL post -> MUST keep exactly 2 rows and upgrade plugin row in place!
    fake.fetch =
        c ->
            new SourcePage(
                List.of(
                    new SourcePost(
                        "1834784185318571",
                        URI.create(
                            "https://www.facebook.com/TestUniversity/posts/1834784185318571"),
                        null,
                        "Streamer tỷ phú nửa đêm cầu cứu Anthropic cấp thêm quota Claude",
                        ContentState.PRESENT,
                        postTime,
                        clock.instant(),
                        List.of()),
                    new SourcePost(
                        "plugin-" + olderTime.getEpochSecond(),
                        URI.create("https://www.facebook.com/TestUniversity"),
                        null,
                        "Bài GraphQL bình thường đã có numeric ID chuẩn",
                        ContentState.PRESENT,
                        olderTime,
                        clock.instant(),
                        List.of())),
                null,
                SourcePage.Boundary.END_REPORTED,
                List.of());
    var run2 = sync.run(s.id(), false);
    assertThat(run2.status()).isEqualTo("SUCCESS");
    assertThat(run2.inserted()).isZero();
    assertThat(posts()).isEqualTo(2);
    var rows =
        jdbc.queryForList(
            "SELECT external_id, canonical_url FROM announcements ORDER BY published_at DESC");
    assertThat(rows.get(0).get("external_id")).isEqualTo("1834784185318571");
    assertThat(rows.get(0).get("canonical_url"))
        .isEqualTo("https://www.facebook.com/TestUniversity/posts/1834784185318571");
    assertThat(rows.get(1).get("external_id")).isEqualTo("1834886905308299");
    assertThat(rows.get(1).get("canonical_url"))
        .isEqualTo("https://www.facebook.com/TestUniversity/posts/1834886905308299");
  }

  @Test
  void sameSecondAndSameOpeningNeverOverwritePostsAndLegacyAliasesUpgradeIdempotently() {
    var s = source();
    String opening = "Thông báo mới dành cho sinh viên trong khoa: ".repeat(4);
    Instant time = clock.instant().minusSeconds(60);
    SourcePost legacy = identityPost("plugin-" + time.getEpochSecond(), opening + "A", time);
    SourcePost graphB = identityPost("200000000002", opening + "B", time);
    fake.fetch =
        c ->
            new SourcePage(
                List.of(legacy, graphB), null, SourcePage.Boundary.END_REPORTED, List.of());
    assertThat(sync.run(s.id(), false).inserted()).isEqualTo(2);
    UUID oldId =
        jdbc.queryForObject(
            "SELECT id FROM announcements WHERE external_id=?", UUID.class, legacy.externalId());
    SourcePost pluginA = identityPost("plugin-v2-alpha", opening + "A", time);
    SourcePost pluginC = identityPost("plugin-v2-charlie", opening + "C", time);
    fake.fetch =
        c ->
            new SourcePage(
                List.of(pluginA, graphB, pluginC),
                null,
                SourcePage.Boundary.END_REPORTED,
                List.of());
    assertThat(sync.run(s.id(), false).inserted()).isEqualTo(1);
    assertThat(sync.run(s.id(), false).inserted()).isZero();
    assertThat(posts()).isEqualTo(3);
    assertThat(
            jdbc.queryForObject(
                "SELECT id FROM announcements WHERE external_id='plugin-v2-alpha'", UUID.class))
        .isEqualTo(oldId);
    assertThat(jdbc.queryForObject("SELECT count(*) FROM announcement_revisions", Long.class))
        .isZero();
  }

  @Test
  void completeContentAliasDoesNotDependOnDateAndAmbiguousOrBlankContentIsKeptSeparate() {
    var s = source();
    Instant time = clock.instant().minusSeconds(60);
    SourcePost plugin =
        identityPost("plugin-v2-alpha", "Nội dung chính xác để ghép hai nguồn", time);
    fake.fetch =
        c -> new SourcePage(List.of(plugin), null, SourcePage.Boundary.END_REPORTED, List.of());
    sync.run(s.id(), false);
    SourcePost graph = identityPost("200000000001", plugin.content(), time.minusSeconds(172800));
    fake.fetch =
        c -> new SourcePage(List.of(graph), null, SourcePage.Boundary.END_REPORTED, List.of());
    assertThat(sync.run(s.id(), false).inserted()).isZero();
    assertThat(posts()).isEqualTo(1);

    SourcePost graphTwin = identityPost("200000000002", graph.content(), time);
    fake.fetch =
        c ->
            new SourcePage(
                List.of(graph, graphTwin), null, SourcePage.Boundary.END_REPORTED, List.of());
    sync.run(s.id(), false);
    SourcePost ambiguous = identityPost("plugin-v2-ambiguous", graph.content(), time);
    SourcePost blank = identityPost("200000000003", "", time);
    SourcePost blankPlugin = identityPost("plugin-v2-blank", "", time);
    fake.fetch =
        c ->
            new SourcePage(
                List.of(ambiguous, blank, blankPlugin),
                null,
                SourcePage.Boundary.END_REPORTED,
                List.of());
    assertThat(sync.run(s.id(), false).inserted()).isEqualTo(3);
    assertThat(posts()).isEqualTo(5);
  }

  private SourcePost identityPost(String id, String content, Instant time) {
    return new SourcePost(
        id,
        URI.create("https://www.facebook.com/TestUniversity/posts/" + id),
        null,
        content,
        content.isEmpty() ? ContentState.NO_CAPTION : ContentState.PRESENT,
        time,
        clock.instant(),
        List.of());
  }
}
