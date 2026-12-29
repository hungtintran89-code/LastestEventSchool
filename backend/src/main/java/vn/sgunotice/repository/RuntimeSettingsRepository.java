package vn.sgunotice.repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** PostgreSQL persistence for admin-managed runtime integration settings (D-30). */
@Repository
@Profile("!foundation")
public class RuntimeSettingsRepository {
  public record SettingEntry(String valueText, boolean secret) {}

  private final JdbcTemplate jdbc;

  public RuntimeSettingsRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public Map<String, SettingEntry> loadAll() {
    Map<String, SettingEntry> result = new LinkedHashMap<>();
    jdbc.query(
        "SELECT setting_key, value_text, is_secret FROM runtime_integration_settings",
        rs -> {
          result.put(
              rs.getString("setting_key"),
              new SettingEntry(rs.getString("value_text"), rs.getBoolean("is_secret")));
        });
    return result;
  }

  @Transactional
  public void upsertAll(Map<String, SettingEntry> entries, String actor, Instant now) {
    Timestamp ts = Timestamp.from(now);
    for (Map.Entry<String, SettingEntry> e : entries.entrySet()) {
      SettingEntry val = e.getValue();
      if (val == null) {
        jdbc.update("DELETE FROM runtime_integration_settings WHERE setting_key = ?", e.getKey());
      } else {
        jdbc.update(
            """
            INSERT INTO runtime_integration_settings (setting_key, value_text, is_secret, updated_at, updated_by)
            VALUES (?, ?, ?, ?, ?)
            ON CONFLICT (setting_key) DO UPDATE
              SET value_text = excluded.value_text,
                  is_secret = excluded.is_secret,
                  updated_at = excluded.updated_at,
                  updated_by = excluded.updated_by
            """,
            e.getKey(),
            val.valueText(),
            val.secret(),
            ts,
            actor);
      }
    }
  }

  @Transactional
  public void recordAudit(String actor, String action, String detailCode) {
    jdbc.update(
        "INSERT INTO admin_audit_events(id, actor, action, resource_id, detail_code) VALUES (?, ?, ?, NULL, ?)",
        UUID.randomUUID(),
        actor,
        action,
        detailCode);
  }
}
