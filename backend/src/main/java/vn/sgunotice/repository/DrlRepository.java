package vn.sgunotice.repository;

import java.net.URI;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import vn.sgunotice.dto.DrlReviewView;

@Repository
@Profile("!foundation")
public class DrlRepository {
  private final JdbcTemplate jdbc;
  private static final String STATUS =
      "CASE WHEN drl_input_hash IS DISTINCT FROM content_hash THEN CASE WHEN drl_input_hash IS NULL THEN 'PENDING' ELSE 'REVIEW' END ELSE drl_status END";

  public DrlRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public List<Map<String, Object>> candidates(String version) {
    return jdbc.queryForList(
        """
        SELECT * FROM announcements WHERE hidden_at IS NULL AND (
          (coalesce(drl_method,'RULES')='RULES' AND
            (drl_input_hash IS DISTINCT FROM content_hash OR drl_rule_version IS DISTINCT FROM ? OR drl_status='PENDING'))
          OR (drl_method='ADMIN' AND drl_status<>'REVIEW' AND drl_input_hash IS DISTINCT FROM content_hash))
        ORDER BY first_seen_at,id LIMIT 50 FOR UPDATE SKIP LOCKED
        """,
        version);
  }

  public Map<String, Object> lock(UUID id) {
    var rows = jdbc.queryForList("SELECT * FROM announcements WHERE id=? FOR UPDATE", id);
    return rows.isEmpty() ? null : rows.getFirst();
  }

  public void save(
      UUID id,
      Boolean value,
      String status,
      String method,
      String reason,
      String evidence,
      String ruleVersion,
      String hash) {
    jdbc.update(
        """
        UPDATE announcements SET has_drl=?,drl_status=?,drl_method=?,drl_reason=?,drl_evidence=?,
          drl_rule_version=?,drl_input_hash=?,drl_evaluated_at=clock_timestamp(),drl_version=drl_version+1
        WHERE id=?
        """,
        value,
        status,
        method,
        reason,
        evidence,
        ruleVersion,
        hash,
        id);
  }

  public void manualNeedsReview(UUID id) {
    jdbc.update(
        "UPDATE announcements SET drl_status='REVIEW',drl_reason='CONTENT_CHANGED',drl_version=drl_version+1 WHERE id=?",
        id);
  }

  public void audit(String actor, UUID id, String outcome) {
    jdbc.update(
        "INSERT INTO admin_audit_events(id,actor,action,resource_id,detail_code) VALUES(?,?,'REVIEW_DRL',?,?)",
        UUID.randomUUID(),
        actor,
        id,
        outcome);
  }

  public List<DrlReviewView> list(String status, int offset) {
    return jdbc.query(
        "SELECT a.*,s.name AS source_name FROM announcements a JOIN sources s ON s.id=a.source_id WHERE a.hidden_at IS NULL AND (?='ALL' OR ("
            + STATUS
            + ")=?) ORDER BY coalesce(published_at,first_seen_at) DESC,a.id DESC LIMIT 21 OFFSET ?",
        (r, i) -> {
          String raw = r.getString("drl_status"), hash = r.getString("content_hash");
          boolean current = hash.equals(r.getString("drl_input_hash"));
          String effective =
              current ? raw : r.getString("drl_input_hash") == null ? "PENDING" : "REVIEW";
          Boolean flag =
              current && "CLASSIFIED".equals(raw) ? r.getObject("has_drl", Boolean.class) : null;
          return new DrlReviewView(
              r.getObject("id", UUID.class),
              r.getString("source_name"),
              r.getString("title"),
              r.getString("content_text"),
              r.getString("content_state"),
              URI.create(r.getString("canonical_url")),
              flag,
              effective,
              r.getString("drl_method"),
              r.getString("drl_reason"),
              r.getString("drl_evidence"),
              hash,
              r.getLong("drl_version"));
        },
        status,
        status,
        offset);
  }
}
