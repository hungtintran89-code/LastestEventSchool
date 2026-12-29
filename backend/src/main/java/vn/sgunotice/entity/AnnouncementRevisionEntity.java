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

@Entity
@Table(name = "announcement_revisions")
public class AnnouncementRevisionEntity {
  @Id private UUID id;

  @Column(name = "announcement_id", nullable = false)
  private UUID announcementId;

  @Column(name = "revision_no", nullable = false)
  private int revisionNo;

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

  @Column(name = "observed_at", nullable = false)
  private Instant observedAt;

  protected AnnouncementRevisionEntity() {}

  public AnnouncementRevisionEntity(
      UUID id,
      UUID announcementId,
      int revisionNo,
      URI canonicalUrl,
      String title,
      String contentText,
      List<MediaReference> mediaReferences,
      ContentState contentState,
      String contentHash,
      Instant publishedAt,
      Instant observedAt) {
    this.id = Objects.requireNonNull(id);
    this.announcementId = Objects.requireNonNull(announcementId);
    if (revisionNo <= 0) {
      throw new IllegalArgumentException("revisionNo must be positive");
    }
    this.revisionNo = revisionNo;
    this.canonicalUrl = Objects.requireNonNull(canonicalUrl).toString();
    this.title = title;
    this.contentText = Objects.requireNonNull(contentText);
    this.mediaReferences = List.copyOf(Objects.requireNonNull(mediaReferences));
    this.contentState = Objects.requireNonNull(contentState);
    this.contentHash = Objects.requireNonNull(contentHash);
    this.publishedAt = publishedAt;
    this.publicationPrecision =
        publishedAt == null ? PublicationPrecision.UNKNOWN : PublicationPrecision.SECOND;
    this.observedAt = Objects.requireNonNull(observedAt);
  }

  public static AnnouncementRevisionEntity snapshotOf(
      UUID id, AnnouncementEntity current, int revisionNo, Instant observedAt) {
    var snapshot =
        new AnnouncementRevisionEntity(
            id,
            current.getId(),
            revisionNo,
            current.getCanonicalUrl(),
            current.getTitle(),
            current.getContentText(),
            current.getMediaReferences(),
            current.getContentState(),
            current.getContentHash(),
            current.getPublishedAt(),
            observedAt);
    snapshot.publicationPrecision = current.getPublicationPrecision();
    return snapshot;
  }

  public UUID getId() {
    return id;
  }

  public UUID getAnnouncementId() {
    return announcementId;
  }

  public int getRevisionNo() {
    return revisionNo;
  }

  public URI getCanonicalUrl() {
    return URI.create(canonicalUrl);
  }

  public String getTitle() {
    return title;
  }

  public String getContentText() {
    return contentText;
  }

  public List<MediaReference> getMediaReferences() {
    return List.copyOf(mediaReferences);
  }

  public ContentState getContentState() {
    return contentState;
  }

  public String getContentHash() {
    return contentHash;
  }

  public Instant getPublishedAt() {
    return publishedAt;
  }

  public PublicationPrecision getPublicationPrecision() {
    return publicationPrecision;
  }

  public Instant getObservedAt() {
    return observedAt;
  }
}
