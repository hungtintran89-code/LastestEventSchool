package vn.sgunotice;

import static org.assertj.core.api.Assertions.*;

import jakarta.persistence.EntityManager;
import java.net.URI;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import vn.sgunotice.crawler.model.*;
import vn.sgunotice.entity.*;
import vn.sgunotice.repository.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("data")
class DatabaseContractIT {
  private static final Instant T = Instant.parse("2026-12-29T00:00:00Z");
  @Autowired JdbcTemplate jdbc;
  @Autowired DataSource dataSource;
  @Autowired Flyway flyway;
  @Autowired SourceRepository sources;
  @Autowired AnnouncementRepository posts;
  @Autowired EntityManager entityManager;
  @Autowired PlatformTransactionManager transactionManager;

  private UUID source() {
    UUID id = UUID.randomUUID();
    sources.saveAndFlush(
        new SourceEntity(
            id,
            "test-" + id,
            "Synthetic test source",
            SourceKind.FACEBOOK_PAGE,
            URI.create("https://example.invalid/page")));
    return id;
  }

  private AnnouncementEntity post(UUID source, String external, Instant published, Instant seen) {
    var media =
        List.of(
            new MediaReference(
                URI.create("https://example.invalid/photo"), MediaReference.Kind.IMAGE, null));
    var observation =
        new SourcePost(
            external,
            URI.create("https://example.invalid/post/" + external),
            null,
            "Synthetic caption",
            ContentState.PRESENT,
            published,
            seen,
            media);
    return posts.saveAndFlush(
        new AnnouncementEntity(UUID.randomUUID(), source, observation, "a".repeat(64), seen));
  }

  @Test
  void cleanDatabaseMigratesAndSecondMigrationIsNoOp() {
    assertThat(flyway.info().applied()).hasSize(7);
    assertThat(flyway.migrate().migrationsExecuted).isZero();
    for (String table :
        List.of(
            "faculties",
            "sources",
            "source_faculties",
            "announcements",
            "announcement_revisions",
            "crawl_runs",
            "source_checkpoints",
            "notification_policies",
            "notification_outbox",
            "sync_cycle_posts",
            "processed_sync_batches",
            "admin_audit_events",
            "user_feedback",
            "notification_subscriptions",
            "notification_subscription_faculties",
            "subscriber_notification_deliveries",
            "runtime_integration_settings"))
      assertThat(jdbc.queryForObject("select to_regclass(?)::text", String.class, table))
          .isEqualTo(table);
    assertThat(
            jdbc.queryForObject(
                "select to_regclass('announcements_visible_feed_idx')::text", String.class))
        .isEqualTo("announcements_visible_feed_idx");
    assertThat(
            jdbc.queryForObject(
                "select to_regclass('announcements_visible_source_feed_idx')::text", String.class))
        .isEqualTo("announcements_visible_source_feed_idx");
  }

  @Test
  @Transactional
  void jpaRoundTripPreservesCaptionUnknownDateAndMedia() {
    var value = post(source(), "roundtrip", null, T);
    entityManager.clear();
    var stored = posts.findById(value.getId()).orElseThrow();
    assertThat(stored.getContentText()).isEqualTo("Synthetic caption");
    assertThat(stored.getPublishedAt()).isNull();
    assertThat(stored.getFirstSeenAt()).isEqualTo(T);
    assertThat(stored.getMediaReferences()).hasSize(1);
  }

  @Test
  @Transactional
  void duplicateExternalIdInSameSourceIsRejected() {
    UUID id = source();
    post(id, "same", T, T);
    assertThatThrownBy(() -> post(id, "same", T, T))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  @Transactional
  void sameExternalIdAcrossDifferentSourcesIsAllowed() {
    var a = post(source(), "same", T, T);
    var b = post(source(), "same", T, T);
    assertThat(a.getId()).isNotEqualTo(b.getId());
    assertThat(posts.findBySourceIdAndExternalId(a.getSourceId(), "same")).isPresent();
    assertThat(posts.findBySourceIdAndExternalId(b.getSourceId(), "same")).isPresent();
  }

  @Test
  @Transactional
  void missingSourceForeignKeyIsRejected() {
    assertThatThrownBy(() -> post(UUID.randomUUID(), "orphan", T, T))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  @Transactional
  void dateFallbackAndKeysetUseStoredDatesNotLastCrawlTime() {
    UUID src = source();
    var old = post(src, "old", T.minusSeconds(100), T);
    var recent = post(src, "recent", T.minusSeconds(50), T);
    var undated = post(src, "undated", null, T);
    jdbc.update(
        "update announcements set last_seen_at=? where id=?",
        Timestamp.from(T.plusSeconds(1000)),
        old.getId());
    var ordered =
        jdbc.queryForList(
            "select id from announcements where source_id=? order by coalesce(published_at,first_seen_at) desc,id desc",
            UUID.class,
            src);
    assertThat(ordered).containsExactly(undated.getId(), recent.getId(), old.getId());
    var next =
        jdbc.queryForList(
            "select id from announcements where source_id=? and (coalesce(published_at,first_seen_at),id)<(?,?) and first_seen_at<=? order by coalesce(published_at,first_seen_at) desc,id desc",
            UUID.class,
            src,
            Timestamp.from(T),
            undated.getId(),
            Timestamp.from(T));
    assertThat(next).containsExactly(recent.getId(), old.getId());
  }

  @Test
  @Transactional
  void firstSeenSnapshotExcludesNewlyDiscoveredPosts() {
    UUID src = source();
    var existing = post(src, "existing", T, T);
    post(src, "later", T.minusSeconds(100), T.plusSeconds(5));
    assertThat(
            jdbc.queryForList(
                "select id from announcements where source_id=? and first_seen_at<=?",
                UUID.class,
                src,
                Timestamp.from(T)))
        .containsExactly(existing.getId());
  }

  @Test
  @Transactional
  void imageOnlyPostIsKeptWithNoInventedCaption() {
    UUID src = source();
    var p =
        new SourcePost(
            "image",
            URI.create("https://example.invalid/image"),
            null,
            "",
            ContentState.NO_CAPTION,
            null,
            T,
            List.of());
    var stored =
        posts.saveAndFlush(new AnnouncementEntity(UUID.randomUUID(), src, p, "b".repeat(64), T));
    assertThat(stored.getContentText()).isEmpty();
    assertThat(stored.getContentState()).isEqualTo(ContentState.NO_CAPTION);
  }

  @Test
  @Transactional
  void revisionsPreserveOriginalAndRejectDuplicateVersion() {
    var p = post(source(), "revised", T, T);
    String sql =
        "insert into announcement_revisions(id,announcement_id,revision_no,canonical_url,content_text,content_state,content_hash,observed_at) values(?,?,1,?,'Original caption','PRESENT',?,?)";
    jdbc.update(
        sql,
        UUID.randomUUID(),
        p.getId(),
        p.getCanonicalUrl().toString(),
        "c".repeat(64),
        Timestamp.from(T));
    assertThat(
            jdbc.queryForObject(
                "select content_text from announcement_revisions where announcement_id=?",
                String.class,
                p.getId()))
        .isEqualTo("Original caption");
    assertThatThrownBy(() ->
            jdbc.update(
                sql,
                UUID.randomUUID(),
                p.getId(),
                p.getCanonicalUrl().toString(),
                "d".repeat(64),
                Timestamp.from(T)))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  @Transactional
  void importingPostsDoesNotAutomaticallyQueueNotifications() {
    post(source(), "history", T.minusSeconds(86400), T);
    assertThat(jdbc.queryForObject("select count(*) from notification_outbox", Integer.class))
        .isZero();
    assertThat(
            jdbc.queryForObject(
                "select count(*) from notification_policies where enabled", Integer.class))
        .isZero();
  }

  @Test
  @Transactional
  void outboxHasUniqueEventAndTarget() {
    var p = post(source(), "outbox", T, T);
    String target = "test-" + UUID.randomUUID();
    jdbc.update("insert into notification_policies(target_key) values(?)", target);
    String sql =
        "insert into notification_outbox(id,announcement_id,event_type,target_key,created_at,next_attempt_at) values(?,?,'NEW_POST',?,?,?)";
    jdbc.update(sql, UUID.randomUUID(), p.getId(), target, Timestamp.from(T), Timestamp.from(T));
    assertThatThrownBy(() ->
            jdbc.update(
                sql, UUID.randomUUID(), p.getId(), target, Timestamp.from(T), Timestamp.from(T)))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  @Transactional
  void notificationActivationRequiresExplicitTime() {
    assertThatThrownBy(() ->
            jdbc.update(
                "insert into notification_policies(target_key,enabled) values(?,true)",
                "test-" + UUID.randomUUID()))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  @Transactional
  void checkpointCannotReferenceAnotherSourcesRun() {
    UUID a = source(), b = source(), run = UUID.randomUUID();
    jdbc.update(
        "insert into crawl_runs(id,source_id,mode,status,started_at) values(?,?,'SCHEDULED','RUNNING',?)",
        run,
        a,
        Timestamp.from(T));
    assertThatThrownBy(() ->
            jdbc.update(
                "insert into source_checkpoints(source_id,last_completed_run_id,updated_at) values(?,?,?)",
                b,
                run,
                Timestamp.from(T)))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  @Transactional
  void terminalRunMustHaveFinishTime() {
    UUID src = source();
    assertThatThrownBy(() ->
            jdbc.update(
                "insert into crawl_runs(id,source_id,mode,status,started_at) values(?,?,'SCHEDULED','SUCCESS',?)",
                UUID.randomUUID(),
                src,
                Timestamp.from(T)))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  @Transactional
  void v2RejectsCredentialedSourceUrl() {
    assertThatThrownBy(() ->
            jdbc.update(
                "insert into sources(id,source_key,name,kind,url) values(?,?,?,'WEBSITE',?)",
                UUID.randomUUID(),
                "bad-url-" + UUID.randomUUID(),
                "Bad URL",
                "https://user:pass@example.invalid/page"))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  @Transactional
  void v2RejectsCredentialedAnnouncementUrl() {
    UUID src = source();
    assertThatThrownBy(() ->
            jdbc.update(
                "insert into announcements(id,source_id,external_id,canonical_url,content_text,content_state,content_hash,first_seen_at,last_seen_at) values(?,?,?,'https://attacker@example.invalid/post','Caption','PRESENT',?,?,?)",
                UUID.randomUUID(),
                src,
                "bad-url-post",
                "f".repeat(64),
                Timestamp.from(T),
                Timestamp.from(T)))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  @Transactional
  void v2RejectsSourceAttemptBeforeSuccessAndAllowsAtInPath() {
    UUID validAtPath = UUID.randomUUID();
    jdbc.update(
        "insert into sources(id,source_key,name,kind,url) values(?,?,?,'FACEBOOK_PAGE',?)",
        validAtPath,
        "at-path-" + validAtPath,
        "Handle in path",
        "https://example.invalid/@sgu");
    assertThat(
            jdbc.queryForObject(
                "select count(*) from sources where id=?", Integer.class, validAtPath))
        .isEqualTo(1);
    assertThatThrownBy(() ->
            jdbc.update(
                "update sources set last_attempt_at=?, last_success_at=? where id=?",
                Timestamp.from(T.minusSeconds(60)),
                Timestamp.from(T),
                validAtPath))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void failedMigrationRollsBackItsDdl() {
    var candidate =
        Flyway.configure()
            .dataSource(dataSource)
            .locations("classpath:db/migration", "classpath:db/failure")
            .load();
    assertThatThrownBy(candidate::migrate).isInstanceOf(FlywayException.class);
    assertThat(jdbc.queryForObject("select to_regclass('m02_should_rollback')::text", String.class))
        .isNull();
    assertThat(flyway.info().applied()).hasSize(7);
  }

  @Test
  void failedTransactionLeavesNoHalfStoredPostOrRevision() {
    UUID sourceId = UUID.randomUUID();
    assertThatThrownBy(() ->
            new TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> {
                  jdbc.update(
                      "insert into sources(id,source_key,name,kind,url) values(?,?,'Synthetic','WEBSITE','https://example.invalid/')",
                      sourceId,
                      "test-" + sourceId);
                  var stored = post(sourceId, "atomic", T, T);
                  jdbc.update(
                      "insert into announcement_revisions(id,announcement_id,revision_no,canonical_url,content_text,content_state,content_hash,observed_at) values(?,?,1,?,'v1','PRESENT',?,?)",
                      UUID.randomUUID(),
                      stored.getId(),
                      stored.getCanonicalUrl().toString(),
                      "e".repeat(64),
                      Timestamp.from(T));
                  throw new IllegalStateException("Synthetic transaction failure");
                }))
        .isInstanceOf(IllegalStateException.class);
    assertThat(
            jdbc.queryForObject("select count(*) from sources where id=?", Integer.class, sourceId))
        .isZero();
    assertThat(
            jdbc.queryForObject(
                "select count(*) from announcements where source_id=?", Integer.class, sourceId))
        .isZero();
  }
}
