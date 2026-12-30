package vn.sgunotice.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import vn.sgunotice.dto.SubscriberDeliveryCandidate;
import vn.sgunotice.dto.TelegramOutboxStatsView;

/**
 * Durable PostgreSQL repository for personal Telegram/Email subscriptions and deliveries (D-28).
 */
@Repository
@Profile("!foundation")
public class SubscriptionRepository {
  public record SubscriptionRow(
      UUID id,
      String channel,
      String destination,
      String destinationHash,
      String scopeMode,
      boolean commonOnly,
      boolean includeCommon,
      String status,
      String verifyCodeHash,
      String verifyTokenHash,
      Instant verifyExpiresAt,
      int verifyAttempts,
      String unsubscribeToken,
      Instant createdAt,
      Instant activatedAt,
      int facultyCount) {}

  public record DeliveryRow(
      UUID id,
      UUID subscriptionId,
      String channel,
      String destination,
      UUID announcementId,
      String sourceName,
      String title,
      String contentText,
      String contentState,
      String originalUrl,
      String triggerType,
      String state,
      int attempts,
      Instant createdAt,
      Instant nextAttemptAt,
      String providerMessageId,
      Instant sentAt,
      String lastErrorCode) {}

  public record SubscriptionCounts(long active, long pendingVerify, long unsubscribed) {}

  private final JdbcTemplate jdbc;

  public SubscriptionRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public int countExistingFaculties(List<UUID> facultyIds) {
    if (facultyIds == null || facultyIds.isEmpty()) {
      return 0;
    }
    String placeholders = String.join(",", facultyIds.stream().map(id -> "?").toList());
    Integer count =
        jdbc.queryForObject(
            "SELECT count(*) FROM faculties WHERE id IN (" + placeholders + ")",
            Integer.class,
            facultyIds.toArray());
    return count == null ? 0 : count;
  }

  @Transactional
  public UUID upsertPending(
      String channel,
      String destination,
      String destinationHash,
      String scopeMode,
      boolean commonOnly,
      boolean includeCommon,
      List<UUID> facultyIds,
      String verifyCodeHash,
      String verifyTokenHash,
      Instant verifyExpiresAt,
      String unsubscribeToken,
      Instant now) {
    UUID candidateId = UUID.randomUUID();
    Timestamp tsNow = Timestamp.from(now);
    UUID id =
        jdbc.queryForObject(
            """
            INSERT INTO notification_subscriptions (
              id, channel, destination, destination_hash, scope_mode, common_only, include_common, status,
              verify_code_hash, verify_token_hash, verify_expires_at, verify_attempts,
              unsubscribe_token, created_at, updated_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, 'PENDING_VERIFY', ?, ?, ?, 0, ?, ?, ?)
            ON CONFLICT (channel, destination_hash) DO UPDATE
              SET destination = excluded.destination,
                  scope_mode = excluded.scope_mode,
                  common_only = excluded.common_only,
                  include_common = excluded.include_common,
                  status = 'PENDING_VERIFY',
                  verify_code_hash = excluded.verify_code_hash,
                  verify_token_hash = excluded.verify_token_hash,
                  verify_expires_at = excluded.verify_expires_at,
                  verify_attempts = 0,
                  updated_at = excluded.updated_at
            RETURNING id
            """,
            UUID.class,
            candidateId,
            channel,
            destination,
            destinationHash,
            scopeMode,
            commonOnly,
            includeCommon,
            verifyCodeHash,
            verifyTokenHash,
            Timestamp.from(verifyExpiresAt),
            unsubscribeToken,
            tsNow,
            tsNow);

    jdbc.update("DELETE FROM notification_subscription_faculties WHERE subscription_id = ?", id);
    if (!commonOnly && facultyIds != null) {
      for (UUID facultyId : facultyIds) {
        jdbc.update(
            """
            INSERT INTO notification_subscription_faculties (subscription_id, faculty_id)
            VALUES (?, ?)
            ON CONFLICT DO NOTHING
            """,
            id,
            facultyId);
      }
    }
    return id;
  }

  public Optional<SubscriptionRow> findByChannelAndDestinationHash(
      String channel, String destinationHash) {
    List<SubscriptionRow> rows =
        jdbc.query(
            """
            SELECT s.*,
              (SELECT count(*) FROM notification_subscription_faculties f WHERE f.subscription_id = s.id) AS faculty_count
            FROM notification_subscriptions s
            WHERE s.channel = ? AND s.destination_hash = ?
            """,
            (rs, n) -> mapSubscription(rs),
            channel,
            destinationHash);
    return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
  }

  public Optional<SubscriptionRow> findById(UUID id) {
    List<SubscriptionRow> rows =
        jdbc.query(
            """
            SELECT s.*,
              (SELECT count(*) FROM notification_subscription_faculties f WHERE f.subscription_id = s.id) AS faculty_count
            FROM notification_subscriptions s
            WHERE s.id = ?
            """,
            (rs, n) -> mapSubscription(rs),
            id);
    return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
  }

  public Optional<SubscriptionRow> findByVerifyTokenHash(String tokenHash) {
    List<SubscriptionRow> rows =
        jdbc.query(
            """
            SELECT s.*,
              (SELECT count(*) FROM notification_subscription_faculties f WHERE f.subscription_id = s.id) AS faculty_count
            FROM notification_subscriptions s
            WHERE s.verify_token_hash = ?
            """,
            (rs, n) -> mapSubscription(rs),
            tokenHash);
    return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
  }

  public Optional<SubscriptionRow> findByUnsubscribeToken(String unsubscribeToken) {
    List<SubscriptionRow> rows =
        jdbc.query(
            """
            SELECT s.*,
              (SELECT count(*) FROM notification_subscription_faculties f WHERE f.subscription_id = s.id) AS faculty_count
            FROM notification_subscriptions s
            WHERE s.unsubscribe_token = ?
            """,
            (rs, n) -> mapSubscription(rs),
            unsubscribeToken);
    return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
  }

  @Transactional
  public int incrementVerifyAttempts(UUID id, Instant now) {
    Integer next =
        jdbc.queryForObject(
            """
            UPDATE notification_subscriptions
            SET verify_attempts = verify_attempts + 1,
                updated_at = ?
            WHERE id = ?
            RETURNING verify_attempts
            """,
            Integer.class,
            Timestamp.from(now),
            id);
    return next == null ? 0 : next;
  }

  @Transactional
  public void setVerifyChallenge(
      UUID id, String verifyCodeHash, Instant verifyExpiresAt, Instant now) {
    jdbc.update(
        """
        UPDATE notification_subscriptions
        SET verify_code_hash = ?,
            verify_expires_at = ?,
            verify_attempts = 0,
            updated_at = ?
        WHERE id = ?
        """,
        verifyCodeHash,
        Timestamp.from(verifyExpiresAt),
        Timestamp.from(now),
        id);
  }

  @Transactional
  public void clearVerifyChallenge(UUID id, Instant now) {
    jdbc.update(
        """
        UPDATE notification_subscriptions
        SET verify_code_hash = NULL,
            verify_token_hash = NULL,
            verify_expires_at = NULL,
            updated_at = ?
        WHERE id = ?
        """,
        Timestamp.from(now),
        id);
  }

  @Transactional
  public void activate(UUID id, Instant now) {
    Timestamp tsNow = Timestamp.from(now);
    jdbc.update(
        """
        UPDATE notification_subscriptions
        SET status = 'ACTIVE',
            activated_at = ?,
            verify_code_hash = NULL,
            verify_token_hash = NULL,
            verify_expires_at = NULL,
            verify_attempts = 0,
            updated_at = ?
        WHERE id = ?
        """,
        tsNow,
        tsNow,
        id);
  }

  @Transactional
  public void unsubscribe(UUID id, Instant now) {
    Timestamp tsNow = Timestamp.from(now);
    jdbc.update(
        """
        UPDATE notification_subscriptions
        SET status = 'UNSUBSCRIBED',
            verify_code_hash = NULL,
            verify_token_hash = NULL,
            verify_expires_at = NULL,
            updated_at = ?
        WHERE id = ?
        """,
        tsNow,
        id);
    jdbc.update(
        """
        UPDATE subscriber_notification_deliveries
        SET state = 'CANCELLED',
            lease_owner = NULL,
            lease_until = NULL
        WHERE subscription_id = ? AND state IN ('PENDING', 'RETRY')
        """,
        id);
  }

  /**
   * Enqueues NEW_POST deliveries for ACTIVE scope_mode='ALL' subscribers inside the caller's
   * existing PostgreSQL sync transaction.
   */
  public int enqueueForNewPost(
      JdbcTemplate txJdbc, UUID announcementId, Instant publishedAt, Instant now) {
    if (announcementId == null) {
      return 0;
    }
    Timestamp tsNow = Timestamp.from(now);
    return txJdbc.update(
        """
        INSERT INTO subscriber_notification_deliveries
          (id, subscription_id, announcement_id, trigger_type, state, attempts, created_at, next_attempt_at)
        SELECT
          gen_random_uuid(),
          sub.id,
          a.id,
          'NEW_POST',
          'PENDING',
          0,
          ?,
          ?
        FROM notification_subscriptions sub
        JOIN announcements a ON a.id = ?
        JOIN sources s ON s.id = a.source_id
        WHERE sub.status = 'ACTIVE'
          AND sub.scope_mode = 'ALL'
          AND sub.activated_at IS NOT NULL
          AND a.hidden_at IS NULL
          AND (
            (a.publication_precision = 'SECOND' AND a.published_at IS NOT NULL AND a.published_at >= sub.activated_at)
            OR (a.publication_precision = 'DAY' AND a.published_at IS NOT NULL AND a.published_at >= (date_trunc('day', sub.activated_at AT TIME ZONE 'UTC') AT TIME ZONE 'UTC') AND a.first_seen_at >= sub.activated_at)
            OR (a.published_at IS NULL AND a.first_seen_at >= sub.activated_at)
          )
          AND (
            (sub.include_common = true AND s.university_wide = true)
            OR (
              sub.common_only = false
              AND EXISTS (
                SELECT 1
                FROM source_faculties sf
                JOIN notification_subscription_faculties nsf
                  ON nsf.faculty_id = sf.faculty_id
                WHERE sf.source_id = s.id AND nsf.subscription_id = sub.id
              )
            )
          )
        ON CONFLICT (subscription_id, announcement_id) DO NOTHING
        """,
        tsNow,
        tsNow,
        announcementId);
  }

  /**
   * Enqueues DRL_CONFIRMED deliveries for ACTIVE scope_mode='DRL_ONLY' subscribers inside the
   * caller's existing DrlService transaction whenever has_drl=true is confirmed (rules or admin).
   */
  public int enqueueForConfirmedDrl(UUID announcementId, Instant now) {
    if (announcementId == null) {
      return 0;
    }
    Timestamp tsNow = Timestamp.from(now);
    return jdbc.update(
        """
        INSERT INTO subscriber_notification_deliveries
          (id, subscription_id, announcement_id, trigger_type, state, attempts, created_at, next_attempt_at)
        SELECT
          gen_random_uuid(),
          sub.id,
          a.id,
          'DRL_CONFIRMED',
          'PENDING',
          0,
          ?,
          ?
        FROM notification_subscriptions sub
        JOIN announcements a ON a.id = ?
        JOIN sources s ON s.id = a.source_id
        WHERE sub.status = 'ACTIVE'
          AND sub.scope_mode = 'DRL_ONLY'
          AND sub.activated_at IS NOT NULL
          AND a.hidden_at IS NULL
          AND (
            (a.publication_precision = 'SECOND' AND a.published_at IS NOT NULL AND a.published_at >= sub.activated_at)
            OR (a.publication_precision = 'DAY' AND a.published_at IS NOT NULL AND a.published_at >= (date_trunc('day', sub.activated_at AT TIME ZONE 'UTC') AT TIME ZONE 'UTC') AND a.first_seen_at >= sub.activated_at)
            OR (a.published_at IS NULL AND a.first_seen_at >= sub.activated_at)
          )
          AND a.has_drl = true
          AND a.drl_status = 'CLASSIFIED'
          AND a.drl_input_hash = a.content_hash
          AND (
            (sub.include_common = true AND s.university_wide = true)
            OR (
              sub.common_only = false
              AND EXISTS (
                SELECT 1
                FROM source_faculties sf
                JOIN notification_subscription_faculties nsf
                  ON nsf.faculty_id = sf.faculty_id
                WHERE sf.source_id = s.id AND nsf.subscription_id = sub.id
              )
            )
          )
        ON CONFLICT (subscription_id, announcement_id) DO NOTHING
        """,
        tsNow,
        tsNow,
        announcementId);
  }

  @Transactional
  public int reclaimExpiredLeases(Instant now) {
    return jdbc.update(
        """
        UPDATE subscriber_notification_deliveries
        SET state = 'UNCERTAIN',
            lease_owner = NULL,
            lease_until = NULL,
            last_error_code = 'WORKER_LEASE_EXPIRED'
        WHERE state = 'PROCESSING'
          AND lease_until <= ?
        """,
        Timestamp.from(now));
  }

  @Transactional
  public List<SubscriberDeliveryCandidate> claimDue(
      String owner, Instant now, Instant leaseUntil, int limit) {
    return jdbc.query(
        """
        WITH due AS (
          SELECT d.id
          FROM subscriber_notification_deliveries d
          JOIN notification_subscriptions sub ON sub.id = d.subscription_id
          WHERE d.state IN ('PENDING', 'RETRY')
            AND d.next_attempt_at <= ?
            AND sub.status = 'ACTIVE'
          ORDER BY d.next_attempt_at ASC, d.id ASC
          LIMIT ?
          FOR UPDATE OF d SKIP LOCKED
        ),
        claimed AS (
          UPDATE subscriber_notification_deliveries d
          SET state = 'PROCESSING',
              attempts = d.attempts + 1,
              lease_owner = ?,
              lease_until = ?
          FROM due
          WHERE d.id = due.id
          RETURNING d.id, d.subscription_id, d.announcement_id, d.trigger_type, d.attempts, d.next_attempt_at
        )
        SELECT
          c.id AS delivery_id,
          c.subscription_id,
          c.announcement_id,
          sub.channel,
          sub.destination,
          sub.unsubscribe_token,
          sub.scope_mode,
          c.trigger_type,
          c.attempts,
          s.name AS source_name,
          a.title,
          a.content_text,
          a.content_state,
          a.canonical_url,
          a.published_at,
          a.first_seen_at,
          a.publication_precision,
          CASE
            WHEN a.drl_status = 'CLASSIFIED' AND a.drl_input_hash = a.content_hash
            THEN a.has_drl
            ELSE NULL
          END AS effective_has_drl
        FROM claimed c
        JOIN notification_subscriptions sub ON sub.id = c.subscription_id
        JOIN announcements a ON a.id = c.announcement_id
        JOIN sources s ON s.id = a.source_id
        ORDER BY c.next_attempt_at ASC, c.id ASC
        """,
        (rs, rowNum) ->
            new SubscriberDeliveryCandidate(
                rs.getObject("delivery_id", UUID.class),
                rs.getObject("subscription_id", UUID.class),
                rs.getObject("announcement_id", UUID.class),
                rs.getString("channel"),
                rs.getString("destination"),
                rs.getString("unsubscribe_token"),
                rs.getString("scope_mode"),
                rs.getString("trigger_type"),
                rs.getInt("attempts"),
                rs.getString("source_name"),
                rs.getString("title"),
                rs.getString("content_text"),
                rs.getString("content_state"),
                rs.getString("canonical_url"),
                instant(rs, "published_at"),
                instant(rs, "first_seen_at"),
                rs.getString("publication_precision"),
                (Boolean) rs.getObject("effective_has_drl")),
        Timestamp.from(now),
        limit,
        owner,
        Timestamp.from(leaseUntil));
  }

  @Transactional
  public int markSent(UUID id, String owner, String providerMessageId, Instant sentAt) {
    return jdbc.update(
        """
        UPDATE subscriber_notification_deliveries
        SET state = 'SENT',
            provider_message_id = ?,
            sent_at = ?,
            lease_owner = NULL,
            lease_until = NULL,
            last_error_code = NULL
        WHERE id = ? AND state = 'PROCESSING' AND lease_owner = ?
        """,
        providerMessageId,
        Timestamp.from(sentAt),
        id,
        owner);
  }

  @Transactional
  public int markRetry(UUID id, String owner, Instant nextAttemptAt, String errorCode) {
    return jdbc.update(
        """
        UPDATE subscriber_notification_deliveries
        SET state = 'RETRY',
            next_attempt_at = ?,
            lease_owner = NULL,
            lease_until = NULL,
            last_error_code = ?
        WHERE id = ? AND state = 'PROCESSING' AND lease_owner = ?
        """,
        Timestamp.from(nextAttemptAt),
        sanitizeCode(errorCode),
        id,
        owner);
  }

  @Transactional
  public int markUncertain(UUID id, String owner, String errorCode) {
    return jdbc.update(
        """
        UPDATE subscriber_notification_deliveries
        SET state = 'UNCERTAIN',
            lease_owner = NULL,
            lease_until = NULL,
            last_error_code = ?
        WHERE id = ? AND state = 'PROCESSING' AND lease_owner = ?
        """,
        sanitizeCode(errorCode),
        id,
        owner);
  }

  @Transactional
  public int markDead(UUID id, String owner, String errorCode) {
    return jdbc.update(
        """
        UPDATE subscriber_notification_deliveries
        SET state = 'DEAD',
            lease_owner = NULL,
            lease_until = NULL,
            last_error_code = ?
        WHERE id = ? AND state = 'PROCESSING' AND lease_owner = ?
        """,
        sanitizeCode(errorCode),
        id,
        owner);
  }

  @Transactional
  public int adminRetry(UUID id, Instant now) {
    return jdbc.update(
        """
        UPDATE subscriber_notification_deliveries
        SET state = 'PENDING',
            attempts = 0,
            next_attempt_at = ?,
            lease_owner = NULL,
            lease_until = NULL,
            last_error_code = NULL
        WHERE id = ? AND state IN ('RETRY', 'UNCERTAIN', 'DEAD')
        """,
        Timestamp.from(now),
        id);
  }

  @Transactional
  public int adminCancel(UUID id) {
    return jdbc.update(
        """
        UPDATE subscriber_notification_deliveries
        SET state = 'CANCELLED',
            lease_owner = NULL,
            lease_until = NULL
        WHERE id = ? AND state IN ('PENDING', 'RETRY', 'UNCERTAIN', 'DEAD')
        """,
        id);
  }

  public SubscriptionCounts subscriptionCounts() {
    long[] counts = new long[3];
    jdbc.query(
        "SELECT status, count(*) AS cnt FROM notification_subscriptions GROUP BY status",
        rs -> {
          switch (rs.getString("status")) {
            case "ACTIVE" -> counts[0] = rs.getLong("cnt");
            case "PENDING_VERIFY" -> counts[1] = rs.getLong("cnt");
            case "UNSUBSCRIBED" -> counts[2] = rs.getLong("cnt");
            default -> {}
          }
        });
    return new SubscriptionCounts(counts[0], counts[1], counts[2]);
  }

  public TelegramOutboxStatsView stats() {
    long[] counts = new long[7];
    jdbc.query(
        "SELECT state, count(*) AS cnt FROM subscriber_notification_deliveries GROUP BY state",
        rs -> {
          switch (rs.getString("state")) {
            case "PENDING" -> counts[0] = rs.getLong("cnt");
            case "PROCESSING" -> counts[1] = rs.getLong("cnt");
            case "RETRY" -> counts[2] = rs.getLong("cnt");
            case "SENT" -> counts[3] = rs.getLong("cnt");
            case "UNCERTAIN" -> counts[4] = rs.getLong("cnt");
            case "DEAD" -> counts[5] = rs.getLong("cnt");
            case "CANCELLED" -> counts[6] = rs.getLong("cnt");
            default -> {}
          }
        });
    return new TelegramOutboxStatsView(
        counts[0], counts[1], counts[2], counts[3], counts[4], counts[5], counts[6]);
  }

  public List<SubscriptionRow> listSubscriptions(int limit) {
    return jdbc.query(
        """
        SELECT s.*,
          (SELECT count(*) FROM notification_subscription_faculties f WHERE f.subscription_id = s.id) AS faculty_count
        FROM notification_subscriptions s
        ORDER BY s.updated_at DESC, s.id DESC
        LIMIT ?
        """,
        (rs, n) -> mapSubscription(rs),
        limit);
  }

  public List<DeliveryRow> listDeliveries(String stateFilter, int limit) {
    if (stateFilter != null && !stateFilter.isBlank()) {
      return jdbc.query(
          """
          SELECT
            d.id, d.subscription_id, sub.channel, sub.destination, d.announcement_id,
            s.name AS source_name, a.title, a.content_text, a.content_state, a.canonical_url,
            d.trigger_type, d.state, d.attempts, d.created_at, d.next_attempt_at,
            d.provider_message_id, d.sent_at, d.last_error_code
          FROM subscriber_notification_deliveries d
          JOIN notification_subscriptions sub ON sub.id = d.subscription_id
          JOIN announcements a ON a.id = d.announcement_id
          JOIN sources s ON s.id = a.source_id
          WHERE d.state = ?
          ORDER BY d.created_at DESC, d.id DESC
          LIMIT ?
          """,
          (rs, n) -> mapDelivery(rs),
          stateFilter,
          limit);
    }
    return jdbc.query(
        """
        SELECT
          d.id, d.subscription_id, sub.channel, sub.destination, d.announcement_id,
          s.name AS source_name, a.title, a.content_text, a.content_state, a.canonical_url,
          d.trigger_type, d.state, d.attempts, d.created_at, d.next_attempt_at,
          d.provider_message_id, d.sent_at, d.last_error_code
        FROM subscriber_notification_deliveries d
        JOIN notification_subscriptions sub ON sub.id = d.subscription_id
        JOIN announcements a ON a.id = d.announcement_id
        JOIN sources s ON s.id = a.source_id
        ORDER BY d.created_at DESC, d.id DESC
        LIMIT ?
        """,
        (rs, n) -> mapDelivery(rs),
        limit);
  }

  @Transactional
  public void recordAudit(String actor, String action, UUID resourceId, String detailCode) {
    jdbc.update(
        "INSERT INTO admin_audit_events(id, actor, action, resource_id, detail_code) VALUES (?, ?, ?, ?, ?)",
        UUID.randomUUID(),
        actor,
        action,
        resourceId,
        sanitizeCode(detailCode));
  }

  private static SubscriptionRow mapSubscription(ResultSet rs) throws SQLException {
    return new SubscriptionRow(
        rs.getObject("id", UUID.class),
        rs.getString("channel"),
        rs.getString("destination"),
        rs.getString("destination_hash"),
        rs.getString("scope_mode"),
        rs.getBoolean("common_only"),
        rs.getBoolean("include_common"),
        rs.getString("status"),
        rs.getString("verify_code_hash"),
        rs.getString("verify_token_hash"),
        instant(rs, "verify_expires_at"),
        rs.getInt("verify_attempts"),
        rs.getString("unsubscribe_token"),
        instant(rs, "created_at"),
        instant(rs, "activated_at"),
        rs.getInt("faculty_count"));
  }

  private static DeliveryRow mapDelivery(ResultSet rs) throws SQLException {
    return new DeliveryRow(
        rs.getObject("id", UUID.class),
        rs.getObject("subscription_id", UUID.class),
        rs.getString("channel"),
        rs.getString("destination"),
        rs.getObject("announcement_id", UUID.class),
        rs.getString("source_name"),
        rs.getString("title"),
        rs.getString("content_text"),
        rs.getString("content_state"),
        rs.getString("canonical_url"),
        rs.getString("trigger_type"),
        rs.getString("state"),
        rs.getInt("attempts"),
        instant(rs, "created_at"),
        instant(rs, "next_attempt_at"),
        rs.getString("provider_message_id"),
        instant(rs, "sent_at"),
        rs.getString("last_error_code"));
  }

  private static String sanitizeCode(String code) {
    if (code == null || !code.matches("[A-Z0-9_]{1,64}")) {
      return "NOTIFICATION_ERROR";
    }
    return code;
  }

  private static Instant instant(ResultSet rs, String column) throws SQLException {
    Timestamp ts = rs.getTimestamp(column);
    return ts == null ? null : ts.toInstant();
  }
}
