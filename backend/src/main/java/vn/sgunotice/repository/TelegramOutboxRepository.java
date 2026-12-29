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
import vn.sgunotice.dto.TelegramOutboxCandidate;
import vn.sgunotice.dto.TelegramOutboxStatsView;

/** Durable PostgreSQL repository for notification_policies and notification_outbox. */
@Repository
@Profile("!foundation")
public class TelegramOutboxRepository {
  public record PolicyRow(String targetKey, boolean enabled, Instant activateFrom) {}

  public record OutboxRow(
      UUID id,
      UUID announcementId,
      String sourceName,
      String title,
      String contentText,
      String contentState,
      String originalUrl,
      Instant publishedAt,
      String targetKey,
      String state,
      int attempts,
      Instant createdAt,
      Instant nextAttemptAt,
      String messageId,
      Instant sentAt,
      String lastErrorCode) {}

  private final JdbcTemplate jdbc;

  public TelegramOutboxRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  /**
   * Enqueues NEW_POST outbox rows inside the caller's existing PostgreSQL transaction. Never
   * enqueues when published_at is null, hidden_at is set, policy is disabled, or published_at
   * precedes activate_from.
   */
  public int enqueueIfEligible(
      JdbcTemplate txJdbc, UUID announcementId, Instant publishedAt, Instant now) {
    if (announcementId == null || publishedAt == null) {
      return 0;
    }
    Timestamp tsNow = Timestamp.from(now);
    return txJdbc.update(
        """
        INSERT INTO notification_outbox
          (id, announcement_id, event_type, target_key, state, attempts, created_at, next_attempt_at)
        SELECT
          gen_random_uuid(),
          a.id,
          'NEW_POST',
          p.target_key,
          'PENDING',
          0,
          ?,
          ?
        FROM notification_policies p
        JOIN announcements a ON a.id = ?
        WHERE p.enabled = true
          AND p.activate_from IS NOT NULL
          AND a.hidden_at IS NULL
          AND a.published_at IS NOT NULL
          AND a.published_at >= p.activate_from
        ON CONFLICT (announcement_id, event_type, target_key) DO NOTHING
        """,
        tsNow,
        tsNow,
        announcementId);
  }

  public Optional<PolicyRow> findPolicy(String targetKey) {
    List<PolicyRow> rows =
        jdbc.query(
            "SELECT target_key, enabled, activate_from FROM notification_policies WHERE target_key = ?",
            (rs, rowNum) ->
                new PolicyRow(
                    rs.getString("target_key"),
                    rs.getBoolean("enabled"),
                    instant(rs, "activate_from")),
            targetKey);
    return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
  }

  @Transactional
  public PolicyRow upsertPolicy(String targetKey, boolean enabled, Instant activateFrom) {
    jdbc.update(
        """
        INSERT INTO notification_policies (target_key, enabled, activate_from)
        VALUES (?, ?, ?)
        ON CONFLICT (target_key) DO UPDATE
          SET enabled = excluded.enabled,
              activate_from = excluded.activate_from
        """,
        targetKey,
        enabled,
        ts(activateFrom));
    return new PolicyRow(targetKey, enabled, activateFrom);
  }

  /**
   * Moves expired PROCESSING leases to UNCERTAIN rather than blindly retrying, because a worker
   * crash mid-HTTP-call leaves Telegram delivery state unknown.
   */
  @Transactional
  public int reclaimExpiredLeases(Instant now) {
    return jdbc.update(
        """
        UPDATE notification_outbox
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
  public List<TelegramOutboxCandidate> claimDue(
      String owner, Instant now, Instant leaseUntil, int limit) {
    return jdbc.query(
        """
        WITH due AS (
          SELECT id
          FROM notification_outbox
          WHERE state IN ('PENDING', 'RETRY')
            AND next_attempt_at <= ?
          ORDER BY next_attempt_at ASC, id ASC
          LIMIT ?
          FOR UPDATE SKIP LOCKED
        ),
        claimed AS (
          UPDATE notification_outbox o
          SET state = 'PROCESSING',
              attempts = o.attempts + 1,
              lease_owner = ?,
              lease_until = ?
          FROM due
          WHERE o.id = due.id
          RETURNING o.id, o.announcement_id, o.target_key, o.attempts, o.next_attempt_at
        )
        SELECT
          c.id AS outbox_id,
          c.announcement_id,
          c.target_key,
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
        JOIN announcements a ON a.id = c.announcement_id
        JOIN sources s ON s.id = a.source_id
        ORDER BY c.next_attempt_at ASC, c.id ASC
        """,
        (rs, rowNum) ->
            new TelegramOutboxCandidate(
                rs.getObject("outbox_id", UUID.class),
                rs.getObject("announcement_id", UUID.class),
                rs.getString("target_key"),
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
  public int markSent(UUID id, String owner, String messageId, Instant sentAt) {
    return jdbc.update(
        """
        UPDATE notification_outbox
        SET state = 'SENT',
            message_id = ?,
            sent_at = ?,
            lease_owner = NULL,
            lease_until = NULL,
            last_error_code = NULL
        WHERE id = ? AND state = 'PROCESSING' AND lease_owner = ?
        """,
        messageId,
        Timestamp.from(sentAt),
        id,
        owner);
  }

  @Transactional
  public int markRetry(UUID id, String owner, Instant nextAttemptAt, String errorCode) {
    return jdbc.update(
        """
        UPDATE notification_outbox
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
        UPDATE notification_outbox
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
        UPDATE notification_outbox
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
        UPDATE notification_outbox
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
        UPDATE notification_outbox
        SET state = 'CANCELLED',
            lease_owner = NULL,
            lease_until = NULL
        WHERE id = ? AND state IN ('PENDING', 'RETRY', 'UNCERTAIN', 'DEAD')
        """,
        id);
  }

  public Optional<OutboxRow> findOutboxById(UUID id) {
    List<OutboxRow> rows =
        jdbc.query(
            """
            SELECT
              o.id, o.announcement_id, s.name AS source_name, a.title, a.content_text,
              a.content_state, a.canonical_url, a.published_at, o.target_key, o.state,
              o.attempts, o.created_at, o.next_attempt_at, o.message_id, o.sent_at,
              o.last_error_code
            FROM notification_outbox o
            JOIN announcements a ON a.id = o.announcement_id
            JOIN sources s ON s.id = a.source_id
            WHERE o.id = ?
            """,
            (rs, n) -> mapOutboxRow(rs),
            id);
    return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
  }

  public List<OutboxRow> listOutbox(String stateFilter, int limit) {
    if (stateFilter != null && !stateFilter.isBlank()) {
      return jdbc.query(
          """
          SELECT
            o.id, o.announcement_id, s.name AS source_name, a.title, a.content_text,
            a.content_state, a.canonical_url, a.published_at, o.target_key, o.state,
            o.attempts, o.created_at, o.next_attempt_at, o.message_id, o.sent_at,
            o.last_error_code
          FROM notification_outbox o
          JOIN announcements a ON a.id = o.announcement_id
          JOIN sources s ON s.id = a.source_id
          WHERE o.state = ?
          ORDER BY o.created_at DESC, o.id DESC
          LIMIT ?
          """,
          (rs, n) -> mapOutboxRow(rs),
          stateFilter,
          limit);
    }
    return jdbc.query(
        """
        SELECT
          o.id, o.announcement_id, s.name AS source_name, a.title, a.content_text,
          a.content_state, a.canonical_url, a.published_at, o.target_key, o.state,
          o.attempts, o.created_at, o.next_attempt_at, o.message_id, o.sent_at,
          o.last_error_code
        FROM notification_outbox o
        JOIN announcements a ON a.id = o.announcement_id
        JOIN sources s ON s.id = a.source_id
        ORDER BY o.created_at DESC, o.id DESC
        LIMIT ?
        """,
        (rs, n) -> mapOutboxRow(rs),
        limit);
  }

  public TelegramOutboxStatsView stats() {
    long[] counts = new long[7];
    jdbc.query(
        "SELECT state, count(*) AS cnt FROM notification_outbox GROUP BY state",
        rs -> {
          String state = rs.getString("state");
          long cnt = rs.getLong("cnt");
          switch (state) {
            case "PENDING" -> counts[0] = cnt;
            case "PROCESSING" -> counts[1] = cnt;
            case "RETRY" -> counts[2] = cnt;
            case "SENT" -> counts[3] = cnt;
            case "UNCERTAIN" -> counts[4] = cnt;
            case "DEAD" -> counts[5] = cnt;
            case "CANCELLED" -> counts[6] = cnt;
            default -> {}
          }
        });
    return new TelegramOutboxStatsView(
        counts[0], counts[1], counts[2], counts[3], counts[4], counts[5], counts[6]);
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

  private static OutboxRow mapOutboxRow(ResultSet rs) throws SQLException {
    return new OutboxRow(
        rs.getObject("id", UUID.class),
        rs.getObject("announcement_id", UUID.class),
        rs.getString("source_name"),
        rs.getString("title"),
        rs.getString("content_text"),
        rs.getString("content_state"),
        rs.getString("canonical_url"),
        instant(rs, "published_at"),
        rs.getString("target_key"),
        rs.getString("state"),
        rs.getInt("attempts"),
        instant(rs, "created_at"),
        instant(rs, "next_attempt_at"),
        rs.getString("message_id"),
        instant(rs, "sent_at"),
        rs.getString("last_error_code"));
  }

  private static String sanitizeCode(String code) {
    if (code == null || !code.matches("[A-Z0-9_]{1,64}")) {
      return "TELEGRAM_ERROR";
    }
    return code;
  }

  private static Timestamp ts(Instant instant) {
    return instant == null ? null : Timestamp.from(instant);
  }

  private static Instant instant(ResultSet rs, String column) throws SQLException {
    Timestamp ts = rs.getTimestamp(column);
    return ts == null ? null : ts.toInstant();
  }
}
