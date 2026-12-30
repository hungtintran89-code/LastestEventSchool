package vn.sgunotice.repository;

import java.net.URI;
import java.sql.*;
import java.time.*;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import vn.sgunotice.crawler.model.*;
import vn.sgunotice.dto.*;

@Repository
@Profile("!foundation")
public class SyncDataRepository {
  private final JsonMapper json;

  public SyncDataRepository(JsonMapper json) {
    this.json = json;
  }

  public SyncCheckpoint checkpoint(JdbcTemplate j, UUID source) {
    var rows =
        j.query(
            "SELECT * FROM source_checkpoints WHERE source_id=?",
            (r, n) ->
                new SyncCheckpoint(
                    r.getObject("cycle_id", UUID.class),
                    r.getBoolean("bootstrapped"),
                    r.getString("resume_cursor"),
                    instant(r, "cursor_expires_at"),
                    r.getString("scan_state"),
                    r.getInt("consecutive_failures"),
                    instant(r, "next_attempt_at")),
            source);
    return rows.isEmpty()
        ? new SyncCheckpoint(null, false, null, null, "{}", 0, Instant.EPOCH)
        : rows.getFirst();
  }

  public UUID begin(JdbcTemplate j, UUID source, Instant now, boolean recovery, UUID cycle) {
    return begin(j, source, now, recovery, false, cycle);
  }

  public UUID begin(
      JdbcTemplate j, UUID source, Instant now, boolean recovery, boolean scheduled, UUID cycle) {
    j.update(
        "UPDATE crawl_runs SET status='PARTIAL',finished_at=?,error_code='WORKER_INTERRUPTED' WHERE source_id=? AND status='RUNNING'",
        Timestamp.from(now),
        source);
    UUID run = UUID.randomUUID();
    j.update(
        "INSERT INTO crawl_runs(id,source_id,mode,status,started_at) VALUES(?,?,?,'RUNNING',?)",
        run,
        source,
        recovery ? "RECOVERY" : (scheduled ? "SCHEDULED" : "MANUAL"),
        Timestamp.from(now));
    j.update(
        "UPDATE sources SET last_attempt_at=greatest(coalesce(last_attempt_at,?),coalesce(last_success_at,?),?) WHERE id=?",
        Timestamp.from(now),
        Timestamp.from(now),
        Timestamp.from(now),
        source);
    if (cycle == null) {
      j.update(
          "INSERT INTO sync_cycle_posts(cycle_id,external_id,was_known) SELECT ?,external_id,true FROM announcements WHERE source_id=?",
          run,
          source);
      j.update(
          "INSERT INTO source_checkpoints(source_id,cycle_id,needs_recovery,updated_at) VALUES(?,?,true,?) ON CONFLICT(source_id) DO UPDATE SET cycle_id=excluded.cycle_id,resume_cursor=NULL,cursor_expires_at=NULL,scan_state='{}'::jsonb,needs_recovery=true,updated_at=excluded.updated_at",
          source,
          run,
          Timestamp.from(now));
    }
    return run;
  }

  public void resetScan(JdbcTemplate j, UUID source, UUID cycle, Instant now) {
    j.update("UPDATE sync_cycle_posts SET seen=false WHERE cycle_id=?", cycle);
    j.update(
        "UPDATE source_checkpoints SET resume_cursor=NULL,cursor_expires_at=NULL,scan_state='{}'::jsonb,updated_at=? WHERE source_id=?",
        Timestamp.from(now),
        source);
  }

  /** null = already seen this cycle; false = new since cycle start. */
  public Boolean visit(JdbcTemplate j, UUID cycle, String id) {
    var rows =
        j.queryForList(
            "SELECT was_known,seen FROM sync_cycle_posts WHERE cycle_id=? AND external_id=?",
            cycle,
            id);
    if (!rows.isEmpty() && Boolean.TRUE.equals(rows.getFirst().get("seen"))) return null;
    boolean known = !rows.isEmpty() && Boolean.TRUE.equals(rows.getFirst().get("was_known"));
    j.update(
        "INSERT INTO sync_cycle_posts(cycle_id,external_id,was_known,seen) VALUES(?,?,false,true) ON CONFLICT(cycle_id,external_id) DO UPDATE SET seen=true",
        cycle,
        id);
    return known;
  }

  public StoredObservation find(JdbcTemplate j, UUID source, String id) {
    var rows =
        j.query(
            "SELECT * FROM announcements WHERE source_id=? AND external_id=?",
            (r, n) -> mapObservation(r),
            source,
            id);
    return rows.isEmpty() ? null : rows.getFirst();
  }

  public List<StoredObservation> findPluginAliasCandidates(
      JdbcTemplate j, UUID source, SourcePost incoming) {
    String content =
        vn.sgunotice.crawler.facebook.FacebookPostIdentity.normalizedContent(incoming.content());
    return j.query(
        "SELECT * FROM announcements WHERE source_id=? AND "
            + (vn.sgunotice.crawler.facebook.FacebookPostIdentity.isPlugin(incoming)
                ? "(external_id NOT LIKE 'plugin-%' OR external_id ~ '^plugin-[0-9]+$')"
                : "external_id LIKE 'plugin-%'")
            + " AND ((? <> '' AND btrim(regexp_replace(normalize(content_text,NFC),'[[:space:]]+',' ','g'))=?) OR canonical_url=?)",
        (r, n) -> mapObservation(r),
        source,
        content,
        content,
        incoming.originalUrl().toString());
  }

  public void upgradeExternalIdentity(
      JdbcTemplate j, UUID id, String externalId, URI canonicalUrl) {
    j.update(
        "UPDATE announcements SET external_id=?, canonical_url=? WHERE id=?",
        externalId,
        canonicalUrl.toString(),
        id);
  }

  private StoredObservation mapObservation(ResultSet r) throws SQLException {
    return new StoredObservation(
        r.getObject("id", UUID.class),
        new SourcePost(
            r.getString("external_id"),
            URI.create(r.getString("canonical_url")),
            r.getString("title"),
            r.getString("content_text"),
            ContentState.valueOf(r.getString("content_state")),
            instant(r, "published_at"),
            instant(r, "last_seen_at"),
            json.readValue(
                r.getString("media_references"), new TypeReference<List<MediaReference>>() {}),
            PublicationPrecision.valueOf(r.getString("publication_precision"))),
        r.getString("content_hash"),
        instant(r, "first_seen_at"));
  }

  public UUID save(
      JdbcTemplate j,
      UUID source,
      StoredObservation old,
      SourcePost p,
      String hash,
      boolean revision,
      Instant now) {
    if (old == null) {
      UUID id = UUID.randomUUID();
      j.update(
          "INSERT INTO announcements(id,source_id,external_id,canonical_url,title,content_text,media_references,content_state,content_hash,published_at,first_seen_at,last_seen_at,publication_precision) VALUES(?,?,?,?,?,?,?::jsonb,?,?,?,?,?,?)",
          id,
          source,
          p.externalId(),
          p.originalUrl().toString(),
          p.title(),
          p.content(),
          json.writeValueAsString(p.media()),
          p.contentState().name(),
          hash,
          ts(p.publishedAt()),
          ts(now),
          ts(p.observedAt().isBefore(now) ? now : p.observedAt()),
          p.publicationPrecision().name());
      return id;
    } else {
      if (revision)
        j.update(
            "INSERT INTO announcement_revisions(id,announcement_id,revision_no,canonical_url,title,content_text,media_references,content_state,content_hash,published_at,observed_at,publication_precision) SELECT ?,id,coalesce((SELECT max(revision_no) FROM announcement_revisions WHERE announcement_id=?),0)+1,canonical_url,title,content_text,media_references,content_state,content_hash,published_at,last_seen_at,publication_precision FROM announcements WHERE id=?",
            UUID.randomUUID(),
            old.id(),
            old.id());
      j.update(
          "UPDATE announcements SET canonical_url=?,title=?,content_text=?,media_references=?::jsonb,content_state=?,content_hash=?,published_at=?,publication_precision=?,last_seen_at=greatest(last_seen_at,?) WHERE id=?",
          p.originalUrl().toString(),
          p.title(),
          p.content(),
          json.writeValueAsString(p.media()),
          p.contentState().name(),
          hash,
          ts(p.publishedAt()),
          p.publicationPrecision().name(),
          ts(p.observedAt()),
          old.id());
      return old.id();
    }
  }

  public boolean processed(JdbcTemplate j, UUID id) {
    return j.queryForObject(
            "SELECT count(*) FROM processed_sync_batches WHERE id=?", Integer.class, id)
        > 0;
  }

  public void expireCursor(JdbcTemplate j, UUID source) {
    j.update("UPDATE source_checkpoints SET cursor_expires_at=NULL WHERE source_id=?", source);
  }

  public void commitBatch(
      JdbcTemplate j,
      UUID batch,
      UUID source,
      UUID cycle,
      String cursor,
      Instant expiry,
      String scan,
      Instant now,
      UUID run,
      int received,
      int inserted,
      int revised,
      List<String> warnings) {
    j.update(
        "UPDATE source_checkpoints SET resume_cursor=?,cursor_expires_at=?,scan_state=?::jsonb,needs_recovery=true,updated_at=? WHERE source_id=? AND cycle_id=?",
        cursor,
        ts(expiry),
        scan,
        ts(now),
        source,
        cycle);
    j.update(
        "UPDATE crawl_runs SET received_count=received_count+?,inserted_count=inserted_count+?,revised_count=revised_count+?,warning_codes=?::jsonb WHERE id=?",
        received,
        inserted,
        revised,
        json.writeValueAsString(warnings),
        run);
    j.update(
        "INSERT INTO processed_sync_batches(id,source_id,cycle_id) VALUES(?,?,?)",
        batch,
        source,
        cycle);
  }

  public void finish(
      JdbcTemplate j,
      UUID source,
      UUID run,
      UUID cycle,
      boolean success,
      boolean blocked,
      String code,
      List<String> warnings,
      Instant now,
      Instant next) {
    int received =
        j.queryForObject("SELECT received_count FROM crawl_runs WHERE id=?", Integer.class, run);
    String status = success ? "SUCCESS" : blocked ? "BLOCKED" : received > 0 ? "PARTIAL" : "FAILED";
    j.update(
        "UPDATE crawl_runs SET status=?,finished_at=?,warning_codes=?::jsonb,error_code=? WHERE id=?",
        status,
        ts(now),
        json.writeValueAsString(warnings),
        code,
        run);
    j.update(
        "UPDATE source_checkpoints SET needs_recovery=?,bootstrapped=bootstrapped OR ?,cycle_id=CASE WHEN ? THEN NULL ELSE cycle_id END,resume_cursor=CASE WHEN ? THEN NULL ELSE resume_cursor END,cursor_expires_at=CASE WHEN ? THEN NULL ELSE cursor_expires_at END,scan_state=CASE WHEN ? THEN '{}'::jsonb ELSE scan_state END,last_completed_run_id=CASE WHEN ? THEN ? ELSE last_completed_run_id END,consecutive_failures=CASE WHEN ? THEN 0 ELSE consecutive_failures+1 END,next_attempt_at=?,updated_at=? WHERE source_id=?",
        !success,
        success,
        success,
        success,
        success,
        success,
        success,
        run,
        success,
        ts(next),
        ts(now),
        source);
    if (success) {
      j.update("DELETE FROM sync_cycle_posts WHERE cycle_id=?", cycle);
      // V2 defines last_attempt_at as latest checked time, never earlier than last_success_at.
      j.update(
          "UPDATE sources SET last_success_at=greatest(coalesce(last_success_at,?),?),last_attempt_at=greatest(coalesce(last_attempt_at,?),coalesce(last_success_at,?),?) WHERE id=?",
          ts(now),
          ts(now),
          ts(now),
          ts(now),
          ts(now),
          source);
    }
  }

  public SyncReport report(JdbcTemplate j, UUID run, UUID source) {
    return j.queryForObject(
        "SELECT * FROM crawl_runs WHERE id=?",
        (r, n) ->
            new SyncReport(
                run,
                source,
                r.getString("status"),
                r.getInt("received_count"),
                r.getInt("inserted_count"),
                r.getInt("revised_count"),
                json.readValue(r.getString("warning_codes"), new TypeReference<List<String>>() {}),
                r.getString("error_code"),
                !r.getString("status").equals("SUCCESS")),
        run);
  }

  private static Timestamp ts(Instant i) {
    return i == null ? null : Timestamp.from(i);
  }

  private static Instant instant(ResultSet r, String field) throws SQLException {
    Timestamp t = r.getTimestamp(field);
    return t == null ? null : t.toInstant();
  }
}
