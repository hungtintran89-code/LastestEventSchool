package vn.sgunotice.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "crawl_runs")
public class CrawlRunEntity {
  public enum Mode {
    INITIAL_IMPORT,
    SCHEDULED,
    RECOVERY,
    MANUAL
  }

  public enum Status {
    RUNNING,
    SUCCESS,
    PARTIAL,
    FAILED,
    BLOCKED
  }

  @Id private UUID id;

  @Column(name = "source_id", nullable = false)
  private UUID sourceId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 32)
  private Mode mode;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 32)
  private Status status;

  @Column(name = "started_at", nullable = false)
  private Instant startedAt;

  @Column(name = "finished_at")
  private Instant finishedAt;

  @Column(name = "received_count", nullable = false)
  private int receivedCount;

  @Column(name = "inserted_count", nullable = false)
  private int insertedCount;

  @Column(name = "revised_count", nullable = false)
  private int revisedCount;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "warning_codes", nullable = false, columnDefinition = "jsonb")
  private List<String> warningCodes;

  @Column(name = "error_code", length = 64)
  private String errorCode;

  protected CrawlRunEntity() {}

  public CrawlRunEntity(
      UUID id,
      UUID sourceId,
      Mode mode,
      Status status,
      Instant startedAt,
      Instant finishedAt,
      int receivedCount,
      int insertedCount,
      int revisedCount,
      List<String> warningCodes,
      String errorCode) {
    this.id = Objects.requireNonNull(id);
    this.sourceId = Objects.requireNonNull(sourceId);
    this.mode = Objects.requireNonNull(mode);
    this.status = Objects.requireNonNull(status);
    this.startedAt = Objects.requireNonNull(startedAt);
    this.finishedAt = finishedAt;
    this.receivedCount = receivedCount;
    this.insertedCount = insertedCount;
    this.revisedCount = revisedCount;
    this.warningCodes = List.copyOf(Objects.requireNonNull(warningCodes));
    this.errorCode = errorCode;
  }

  public UUID getId() {
    return id;
  }

  public UUID getSourceId() {
    return sourceId;
  }

  public Mode getMode() {
    return mode;
  }

  public Status getStatus() {
    return status;
  }

  public Instant getStartedAt() {
    return startedAt;
  }

  public Instant getFinishedAt() {
    return finishedAt;
  }

  public int getReceivedCount() {
    return receivedCount;
  }

  public int getInsertedCount() {
    return insertedCount;
  }

  public int getRevisedCount() {
    return revisedCount;
  }

  public List<String> getWarningCodes() {
    return List.copyOf(warningCodes);
  }

  public String getErrorCode() {
    return errorCode;
  }
}
