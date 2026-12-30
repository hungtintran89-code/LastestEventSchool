package vn.sgunotice.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import vn.sgunotice.crawler.model.ContentState;
import vn.sgunotice.crawler.model.MediaReference;
import vn.sgunotice.crawler.model.PublicationPrecision;
import vn.sgunotice.crawler.model.SourcePost;

@Entity
@Table(name = "announcements")
public class AnnouncementEntity {
  @Id private UUID id;

  @Column(name = "source_id", nullable = false)
  private UUID sourceId;

  @Column(name = "external_id", nullable = false, length = 256)
  private String externalId;

  @Column(name = "canonical_url", nullable = false, columnDefinition = "text")
  private String canonicalUrl;

  @Column(columnDefinition = "text")
  private String title;

  @Column(name = "content_text", nullable = false, columnDefinition = "text")
  private String contentText;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "media_references", nullable = false, columnDefinition = "jsonb")
  private List<MediaReference> mediaReferences;

  @Enumerated(EnumType.STRING)
  @Column(name = "content_state", nullable = false, length = 32)
  private ContentState contentState;

  @Column(name = "content_hash", nullable = false, length = 64)
  private String contentHash;

  @Column(name = "published_at")
  private Instant publishedAt;

  @Enumerated(EnumType.STRING)
  @Column(name = "publication_precision", nullable = false, length = 16)
  private PublicationPrecision publicationPrecision;

  @Column(name = "first_seen_at", nullable = false)
  private Instant firstSeenAt;

  @Column(name = "last_seen_at", nullable = false)
  private Instant lastSeenAt;

  @Column(name = "hidden_at")
  private Instant hiddenAt;

  protected AnnouncementEntity() {}

  public AnnouncementEntity(
      UUID id, UUID sourceId, SourcePost post, String contentHash, Instant firstSeenAt) {
    Objects.requireNonNull(id);
    Objects.requireNonNull(sourceId);
    Objects.requireNonNull(post);
    Objects.requireNonNull(firstSeenAt);
    this.id = id;
    this.sourceId = sourceId;
    this.externalId = post.externalId();
    this.canonicalUrl = post.originalUrl().toString();
    this.title = post.title();
    this.contentText = post.content();
    this.contentState = post.contentState();
    this.contentHash = contentHash;
    this.mediaReferences = List.copyOf(post.media());
    this.publishedAt = post.publishedAt();
    this.publicationPrecision = post.publicationPrecision();
    this.firstSeenAt = firstSeenAt;
    this.lastSeenAt = post.observedAt().isBefore(firstSeenAt) ? firstSeenAt : post.observedAt();
    this.hiddenAt = null;
  }

  public void touchLastSeen(Instant observedAt) {
    Objects.requireNonNull(observedAt);
    if (observedAt.isAfter(this.lastSeenAt)) {
      this.lastSeenAt = observedAt;
    }
  }

  public void applyRevision(
      URI canonicalUrl,
      String title,
      String contentText,
      ContentState contentState,
      String contentHash,
      List<MediaReference> mediaReferences,
      Instant publishedAt,
      Instant observedAt) {
    SourcePost.requireHttps(canonicalUrl);
    Objects.requireNonNull(contentText);
    Objects.requireNonNull(contentState);
    Objects.requireNonNull(contentHash);
    Objects.requireNonNull(mediaReferences);
    Objects.requireNonNull(observedAt);
    this.canonicalUrl = canonicalUrl.toString();
    this.title = title;
    this.contentText = contentText;
    this.contentState = contentState;
    this.contentHash = contentHash;
    this.mediaReferences = List.copyOf(mediaReferences);
    if (!Objects.equals(this.publishedAt, publishedAt))
      this.publicationPrecision =
          publishedAt == null ? PublicationPrecision.UNKNOWN : PublicationPrecision.SECOND;
    this.publishedAt = publishedAt;
    touchLastSeen(observedAt);
  }

  public void hide(Instant hiddenAt) {
    this.hiddenAt = Objects.requireNonNull(hiddenAt);
  }

  public Instant displayTime() {
    return publishedAt != null ? publishedAt : firstSeenAt;
  }

  public UUID getId() {
    return id;
  }

  public UUID getSourceId() {
    return sourceId;
  }

  public String getExternalId() {
    return externalId;
  }

  public String getTitle() {
    return title;
  }

  public String getContentText() {
    return contentText;
  }

  public ContentState getContentState() {
    return contentState;
  }

  public String getContentHash() {
    return contentHash;
  }

  @Column(name = "has_drl", insertable = false, updatable = false)
  private Boolean hasDrl;

  @Column(name = "drl_status", nullable = false, insertable = false, updatable = false)
  private String drlStatus = "PENDING";

  @Column(name = "drl_input_hash", insertable = false, updatable = false)
  private String drlInputHash;

  public String getDrlStatus() {
    return Objects.equals(contentHash, drlInputHash)
        ? drlStatus
        : drlInputHash == null ? "PENDING" : "REVIEW";
  }

  public Boolean getHasDrl() {
    return "CLASSIFIED".equals(getDrlStatus()) ? hasDrl : null;
  }

  public List<MediaReference> getMediaReferences() {
    return List.copyOf(mediaReferences);
  }

  public Instant getPublishedAt() {
    return publishedAt;
  }

  public PublicationPrecision getPublicationPrecision() {
    return publicationPrecision;
  }

  public Instant getFirstSeenAt() {
    return firstSeenAt;
  }

  public Instant getLastSeenAt() {
    return lastSeenAt;
  }

  public Instant getHiddenAt() {
    return hiddenAt;
  }

  public URI getCanonicalUrl() {
    return URI.create(canonicalUrl);
  }
}
