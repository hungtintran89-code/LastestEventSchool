package vn.sgunotice.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.net.URI;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import vn.sgunotice.crawler.model.SourceKind;
import vn.sgunotice.crawler.model.SourcePost;

@Entity
@Table(name = "sources")
public class SourceEntity {
  @Id private UUID id;

  @Column(name = "source_key", nullable = false, length = 128)
  private String sourceKey;

  @Column(nullable = false, columnDefinition = "text")
  private String name;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 32)
  private SourceKind kind;

  @Column(nullable = false, columnDefinition = "text")
  private String url;

  @Column(nullable = false)
  private boolean enabled;

  @Column(name = "university_wide", nullable = false)
  private boolean universityWide;

  @Column(name = "last_attempt_at")
  private Instant lastAttemptAt;

  @Column(name = "last_success_at")
  private Instant lastSuccessAt;

  protected SourceEntity() {}

  public SourceEntity(UUID id, String sourceKey, String name, SourceKind kind, URI url) {
    Objects.requireNonNull(id);
    if (sourceKey == null || sourceKey.isBlank() || sourceKey.length() > 128) {
      throw new IllegalArgumentException("Invalid sourceKey");
    }
    if (name == null || name.isBlank()) {
      throw new IllegalArgumentException("Invalid source name");
    }
    Objects.requireNonNull(kind);
    SourcePost.requireHttps(url);
    this.id = id;
    this.sourceKey = sourceKey.trim();
    this.name = name.trim();
    this.kind = kind;
    this.url = url.toString();
    this.enabled = false;
    this.universityWide = false;
  }

  public void updateMetadata(String name, URI url) {
    if (name != null && !name.isBlank()) {
      this.name = name.trim();
    }
    if (url != null) {
      SourcePost.requireHttps(url);
      this.url = url.toString();
    }
  }

  public void recordObservation(Instant attemptAt, Instant successAt) {
    if (successAt != null
        && (this.lastSuccessAt == null || successAt.isAfter(this.lastSuccessAt))) {
      this.lastSuccessAt = successAt;
    }
    Instant effectiveAttempt = attemptAt;
    if (effectiveAttempt == null) {
      effectiveAttempt = successAt;
    } else if (this.lastSuccessAt != null && effectiveAttempt.isBefore(this.lastSuccessAt)) {
      effectiveAttempt = this.lastSuccessAt;
    }
    if (effectiveAttempt != null
        && (this.lastAttemptAt == null || effectiveAttempt.isAfter(this.lastAttemptAt))) {
      this.lastAttemptAt = effectiveAttempt;
    }
    if (this.lastSuccessAt != null
        && this.lastAttemptAt != null
        && this.lastAttemptAt.isBefore(this.lastSuccessAt)) {
      this.lastAttemptAt = this.lastSuccessAt;
    }
  }

  public UUID getId() {
    return id;
  }

  public String getSourceKey() {
    return sourceKey;
  }

  public String getName() {
    return name;
  }

  public SourceKind getKind() {
    return kind;
  }

  public URI getUrl() {
    return URI.create(url);
  }

  public boolean isEnabled() {
    return enabled;
  }

  public boolean isUniversityWide() {
    return universityWide;
  }

  public Instant getLastAttemptAt() {
    return lastAttemptAt;
  }

  public Instant getLastSuccessAt() {
    return lastSuccessAt;
  }
}
