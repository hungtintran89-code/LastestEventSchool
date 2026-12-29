package vn.sgunotice.repository;

import java.net.URI;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import vn.sgunotice.crawler.model.SourceKind;
import vn.sgunotice.dto.*;

/**
 * SQL lives here; source validation, permissions and transaction orchestration live in services.
 */
@Repository
@Profile("!foundation")
public class AdminCatalogRepository {
  private final SyncStore store;
  private final JsonMapper json;

  public AdminCatalogRepository(SyncStore store, JsonMapper json) {
    this.store = store;
    this.json = json;
  }

  public List<FacultyView> faculties() {
    return store
        .read()
        .query(
            "SELECT * FROM faculties ORDER BY name,id",
            (r, n) ->
                new FacultyView(
                    r.getObject("id", UUID.class),
                    r.getString("faculty_key"),
                    r.getString("name")));
  }

  public UUID facultyId(JdbcTemplate j, String key) {
    var ids = j.queryForList("SELECT id FROM faculties WHERE faculty_key=?", UUID.class, key);
    return ids.isEmpty() ? null : ids.getFirst();
  }

  public boolean facultyExists(JdbcTemplate j, UUID id) {
    return j.queryForObject("SELECT count(*) FROM faculties WHERE id=?", Integer.class, id) > 0;
  }

  public void saveFaculty(JdbcTemplate j, UUID id, String key, String name) {
    j.update(
        "INSERT INTO faculties(id,faculty_key,name) VALUES(?,?,?) ON CONFLICT(id) DO UPDATE SET faculty_key=excluded.faculty_key,name=excluded.name",
        id,
        key,
        name);
  }

  public int countSourcesForFaculty(JdbcTemplate j, UUID facultyId) {
    Integer count =
        j.queryForObject(
            "SELECT count(*) FROM source_faculties WHERE faculty_id=?", Integer.class, facultyId);
    return count == null ? 0 : count;
  }

  public void deleteFaculty(JdbcTemplate j, UUID facultyId) {
    j.update("DELETE FROM notification_subscription_faculties WHERE faculty_id=?", facultyId);
    j.update("DELETE FROM faculties WHERE id=?", facultyId);
  }

  public List<UUID> duplicates(
      JdbcTemplate j, String key, SourceKind kind, String providerId, URI url) {
    return j.queryForList(
        "SELECT id FROM sources WHERE source_key=? OR (kind=? AND (external_provider_id=? OR lower(regexp_replace(url,'^https://(web|m)\\.facebook\\.com','https://www.facebook.com'))=lower(?)))",
        UUID.class,
        key,
        kind.name(),
        providerId,
        url.toString());
  }

  public void insertSource(
      JdbcTemplate j,
      UUID id,
      String key,
      String name,
      SourceKind kind,
      URI url,
      boolean common,
      String providerId,
      Instant validatedAt) {
    j.update(
        "INSERT INTO sources(id,source_key,name,kind,url,university_wide,enabled,external_provider_id,validated_at) VALUES(?,?,?,?,?,?,false,?,?)",
        id,
        key,
        name,
        kind.name(),
        url.toString(),
        common,
        providerId,
        Timestamp.from(validatedAt));
  }

  public void updateSource(JdbcTemplate j, UUID id, String name, boolean common) {
    j.update(
        "UPDATE sources SET name=?,university_wide=?,config_version=config_version+1 WHERE id=?",
        name,
        common,
        id);
    j.update("DELETE FROM source_faculties WHERE source_id=?", id);
  }

  public void validated(JdbcTemplate j, UUID id, String providerId, Instant at) {
    j.update(
        "UPDATE sources SET external_provider_id=?,validated_at=?,config_version=config_version+1 WHERE id=?",
        providerId,
        Timestamp.from(at),
        id);
  }

  public void enabled(JdbcTemplate j, UUID id, boolean enabled) {
    j.update(
        "UPDATE sources SET enabled=?,config_version=config_version+1 WHERE id=?", enabled, id);
  }

  public void bind(JdbcTemplate j, UUID source, UUID faculty) {
    j.update("INSERT INTO source_faculties(source_id,faculty_id) VALUES(?,?)", source, faculty);
  }

  public void deleteSourceCascade(JdbcTemplate j, UUID id) {
    j.update(
        "DELETE FROM subscriber_notification_deliveries WHERE announcement_id IN (SELECT id FROM announcements WHERE source_id=?)",
        id);
    j.update(
        "DELETE FROM notification_outbox WHERE announcement_id IN (SELECT id FROM announcements WHERE source_id=?)",
        id);
    j.update(
        "DELETE FROM announcement_revisions WHERE announcement_id IN (SELECT id FROM announcements WHERE source_id=?)",
        id);
    j.update("DELETE FROM announcements WHERE source_id=?", id);
    j.update("DELETE FROM source_checkpoints WHERE source_id=?", id);
    j.update("DELETE FROM processed_sync_batches WHERE source_id=?", id);
    j.update(
        "DELETE FROM sync_cycle_posts WHERE cycle_id IN (SELECT id FROM crawl_runs WHERE source_id=?)",
        id);
    j.update("DELETE FROM crawl_runs WHERE source_id=?", id);
    j.update("DELETE FROM source_faculties WHERE source_id=?", id);
    j.update("DELETE FROM sources WHERE id=?", id);
  }

  public void audit(JdbcTemplate j, String actor, String action, UUID id, String code) {
    j.update(
        "INSERT INTO admin_audit_events(id,actor,action,resource_id,detail_code) VALUES(?,?,?,?,?)",
        UUID.randomUUID(),
        actor,
        action,
        id,
        code);
  }

  public List<AdminRunView> runs(UUID id) {
    return store
        .read()
        .query(
            "SELECT * FROM crawl_runs WHERE source_id=? ORDER BY started_at DESC,id DESC LIMIT 30",
            (r, n) ->
                new AdminRunView(
                    r.getObject("id", UUID.class),
                    r.getString("mode"),
                    r.getString("status"),
                    r.getTimestamp("started_at").toInstant(),
                    r.getTimestamp("finished_at") == null
                        ? null
                        : r.getTimestamp("finished_at").toInstant(),
                    r.getInt("received_count"),
                    r.getInt("inserted_count"),
                    r.getInt("revised_count"),
                    json.readValue(
                        r.getString("warning_codes"), new TypeReference<List<String>>() {}),
                    r.getString("error_code")),
            id);
  }

  public Map<String, Object> checkpoint(UUID id) {
    var rows =
        store
            .read()
            .queryForList(
                "SELECT needs_recovery,bootstrapped,history_scope,consecutive_failures,next_attempt_at,updated_at FROM source_checkpoints WHERE source_id=?",
                id);
    return rows.isEmpty()
        ? Map.of("bootstrapped", false, "history_scope", "WINDOW_ONLY")
        : rows.getFirst();
  }
}
