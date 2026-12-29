package vn.sgunotice.repository;

import java.sql.*;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import javax.sql.DataSource;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.stereotype.Repository;
import vn.sgunotice.crawler.model.SourceKind;
import vn.sgunotice.dto.SourceConfiguration;

/** Every sync write uses the exact JDBC session holding the source lock. */
@Repository
@Profile("!foundation")
public class SyncStore {
  private final DataSource dataSource;
  private final JdbcTemplate jdbc;

  public SyncStore(DataSource dataSource) {
    this.dataSource = dataSource;
    this.jdbc = new JdbcTemplate(dataSource);
  }

  public JdbcTemplate read() {
    return jdbc;
  }

  public List<SourceConfiguration> sources() {
    return jdbc.query("SELECT * FROM sources ORDER BY name,id", (r, n) -> source(r));
  }

  public SourceConfiguration source(UUID id) {
    return source(jdbc, id);
  }

  public static SourceConfiguration source(JdbcTemplate j, UUID id) {
    List<SourceConfiguration> rows =
        j.query("SELECT * FROM sources WHERE id=?", (r, n) -> source(r), id);
    if (rows.isEmpty()) return null;
    var s = rows.getFirst();
    return new SourceConfiguration(
        s.id(),
        s.key(),
        s.name(),
        s.kind(),
        s.url(),
        s.enabled(),
        s.universityWide(),
        j.queryForList(
            "SELECT faculty_id FROM source_faculties WHERE source_id=? ORDER BY faculty_id",
            UUID.class,
            id),
        s.externalProviderId(),
        s.validatedAt(),
        s.version());
  }

  private static SourceConfiguration source(ResultSet r) throws SQLException {
    Timestamp v = r.getTimestamp("validated_at");
    return new SourceConfiguration(
        r.getObject("id", UUID.class),
        r.getString("source_key"),
        r.getString("name"),
        SourceKind.valueOf(r.getString("kind")),
        java.net.URI.create(r.getString("url")),
        r.getBoolean("enabled"),
        r.getBoolean("university_wide"),
        List.of(),
        r.getString("external_provider_id"),
        v == null ? null : v.toInstant(),
        r.getLong("config_version"));
  }

  public List<UUID> due(Instant now) {
    return jdbc.queryForList(
        "SELECT s.id FROM sources s LEFT JOIN source_checkpoints c ON c.source_id=s.id WHERE s.enabled AND s.validated_at IS NOT NULL AND (c.next_attempt_at IS NULL OR c.next_attempt_at<=?) ORDER BY c.next_attempt_at NULLS FIRST,s.id LIMIT 20",
        UUID.class,
        Timestamp.from(now));
  }

  public Session acquire(UUID sourceId) {
    Connection c = null;
    try {
      c = dataSource.getConnection();
      c.setAutoCommit(true);
      var j = new JdbcTemplate(new SingleConnectionDataSource(c, true));
      j.setQueryTimeout(10);
      if (!Boolean.TRUE.equals(
          j.queryForObject("SELECT pg_try_advisory_lock_shared(60949,1)", Boolean.class))) {
        c.close();
        return null;
      }
      if (!Boolean.TRUE.equals(
          j.queryForObject(
              "SELECT pg_try_advisory_lock(hashtextextended(?,0))",
              Boolean.class,
              "sgu:sync:" + sourceId))) {
        j.queryForObject("SELECT pg_advisory_unlock_shared(60949,1)", Boolean.class);
        c.close();
        return null;
      }
      return new Session(c, j, sourceId);
    } catch (SQLException | RuntimeException e) {
      if (c != null)
        try {
          c.abort(Runnable::run);
          c.close();
        } catch (SQLException ignored) {
        }
      throw new org.springframework.dao.DataAccessResourceFailureException(
          "Cannot acquire source session", e);
    }
  }

  public static final class Session implements AutoCloseable {
    private final Connection connection;
    private final UUID sourceId;
    private final JdbcTemplate jdbc;

    private Session(Connection c, JdbcTemplate j, UUID id) {
      connection = c;
      jdbc = j;
      sourceId = id;
    }

    public JdbcTemplate jdbc() {
      return jdbc;
    }

    public <T> T transaction(Function<JdbcTemplate, T> action) {
      try {
        connection.setAutoCommit(false);
        T result = action.apply(jdbc);
        connection.commit();
        return result;
      } catch (SQLException e) {
        rollback();
        throw new org.springframework.dao.DataAccessResourceFailureException(
            "Sync transaction failed", e);
      } catch (RuntimeException | Error e) {
        rollback();
        throw e;
      } finally {
        try {
          if (!connection.isClosed()) connection.setAutoCommit(true);
        } catch (SQLException ignored) {
        }
      }
    }

    private void rollback() {
      try {
        connection.rollback();
      } catch (SQLException ignored) {
      }
    }

    public void close() {
      try {
        if (!connection.isClosed()) {
          jdbc.queryForObject(
              "SELECT pg_advisory_unlock(hashtextextended(?,0))",
              Boolean.class,
              "sgu:sync:" + sourceId);
          jdbc.queryForObject("SELECT pg_advisory_unlock_shared(60949,1)", Boolean.class);
        }
      } catch (RuntimeException | SQLException e) {
        try {
          connection.abort(Runnable::run);
        } catch (SQLException ignored) {
        }
      } finally {
        try {
          connection.close();
        } catch (SQLException ignored) {
        }
      }
    }
  }
}
