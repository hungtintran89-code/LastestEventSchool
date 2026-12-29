package vn.sgunotice.repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import vn.sgunotice.dto.AdminFeedbackView;
import vn.sgunotice.dto.FeedbackCategory;
import vn.sgunotice.dto.FeedbackStatus;

@Repository
@Profile("!foundation")
public class FeedbackRepository {
  private final JdbcTemplate jdbc;

  public FeedbackRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public void insert(
      UUID id, FeedbackCategory category, String message, String contact, Instant createdAt) {
    jdbc.update(
        "INSERT INTO user_feedback(id,category,message,contact,status,created_at) VALUES(?,?,?,?,'NEW',?)",
        id,
        category.name(),
        message,
        contact,
        Timestamp.from(createdAt));
  }

  public List<AdminFeedbackView> list(FeedbackStatus status, int limit) {
    if (status == null) {
      return jdbc.query(
          "SELECT id,category,message,contact,status,created_at FROM user_feedback ORDER BY created_at DESC,id DESC LIMIT ?",
          (r, n) -> mapRow(r),
          limit);
    }
    return jdbc.query(
        "SELECT id,category,message,contact,status,created_at FROM user_feedback WHERE status=? ORDER BY created_at DESC,id DESC LIMIT ?",
        (r, n) -> mapRow(r),
        status.name(),
        limit);
  }

  public AdminFeedbackView findById(UUID id) {
    List<AdminFeedbackView> rows =
        jdbc.query(
            "SELECT id,category,message,contact,status,created_at FROM user_feedback WHERE id=?",
            (r, n) -> mapRow(r),
            id);
    return rows.isEmpty() ? null : rows.getFirst();
  }

  public boolean updateStatus(UUID id, FeedbackStatus status) {
    return jdbc.update("UPDATE user_feedback SET status=? WHERE id=?", status.name(), id) > 0;
  }

  public boolean deleteById(UUID id) {
    return jdbc.update("DELETE FROM user_feedback WHERE id=?", id) > 0;
  }

  public void audit(String actor, String action, UUID resourceId, String detailCode) {
    jdbc.update(
        "INSERT INTO admin_audit_events(id,actor,action,resource_id,detail_code) VALUES(?,?,?,?,?)",
        UUID.randomUUID(),
        actor,
        action,
        resourceId,
        detailCode);
  }

  private static AdminFeedbackView mapRow(java.sql.ResultSet r) throws java.sql.SQLException {
    return new AdminFeedbackView(
        r.getObject("id", UUID.class),
        FeedbackCategory.valueOf(r.getString("category")),
        r.getString("message"),
        r.getString("contact"),
        FeedbackStatus.valueOf(r.getString("status")),
        r.getTimestamp("created_at").toInstant());
  }
}
