package vn.sgunotice.dto;

import java.net.URI;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import vn.sgunotice.crawler.model.ContentState;
import vn.sgunotice.crawler.model.PublicationPrecision;
import vn.sgunotice.crawler.model.SourceKind;
import vn.sgunotice.crawler.model.SourcePost;

/** Public excerpt, never raw source JSON or the full stored caption. */
public record AnnouncementView(
    UUID id,
    UUID sourceId,
    String sourceName,
    SourceKind sourceKind,
    String label,
    String excerpt,
    URI originalUrl,
    Instant publishedAt,
    Instant firstSeenAt,
    Instant displayTime,
    DateBasis dateBasis,
    ContentState contentState,
    PublicationPrecision publicationPrecision,
    Boolean hasDrl,
    String drlStatus) {
  public AnnouncementView(
      UUID id,
      UUID sourceId,
      String sourceName,
      SourceKind sourceKind,
      String label,
      String excerpt,
      URI originalUrl,
      Instant publishedAt,
      Instant firstSeenAt,
      Instant displayTime,
      DateBasis dateBasis,
      ContentState contentState,
      PublicationPrecision precision) {
    this(
        id,
        sourceId,
        sourceName,
        sourceKind,
        label,
        excerpt,
        originalUrl,
        publishedAt,
        firstSeenAt,
        displayTime,
        dateBasis,
        contentState,
        precision,
        null,
        "PENDING");
  }

  public AnnouncementView(
      UUID id,
      UUID sourceId,
      String sourceName,
      SourceKind sourceKind,
      String label,
      String excerpt,
      URI originalUrl,
      Instant publishedAt,
      Instant firstSeenAt,
      Instant displayTime,
      DateBasis dateBasis,
      ContentState contentState) {
    this(
        id,
        sourceId,
        sourceName,
        sourceKind,
        label,
        excerpt,
        originalUrl,
        publishedAt,
        firstSeenAt,
        displayTime,
        dateBasis,
        contentState,
        publishedAt == null ? PublicationPrecision.UNKNOWN : PublicationPrecision.SECOND);
  }

  public enum DateBasis {
    PUBLISHED,
    FIRST_SEEN
  }

  public AnnouncementView {
    publicationPrecision =
        publicationPrecision == null
            ? (publishedAt == null ? PublicationPrecision.UNKNOWN : PublicationPrecision.SECOND)
            : publicationPrecision;
    if ((publishedAt == null) != (publicationPrecision == PublicationPrecision.UNKNOWN))
      throw new IllegalArgumentException("Invalid publication precision");
    Objects.requireNonNull(id);
    Objects.requireNonNull(sourceId);
    Objects.requireNonNull(sourceKind);
    Objects.requireNonNull(firstSeenAt);
    Objects.requireNonNull(dateBasis);
    Objects.requireNonNull(contentState);
    SourcePost.requireHttps(originalUrl);
    if (sourceName == null
        || sourceName.isBlank()
        || label == null
        || label.isBlank()
        || label.codePointCount(0, label.length()) > 160)
      throw new IllegalArgumentException("Invalid public label/source name");
    if (!Objects.equals(displayTime, publishedAt == null ? firstSeenAt : publishedAt))
      throw new IllegalArgumentException("Incorrect displayTime");
    if (dateBasis != (publishedAt == null ? DateBasis.FIRST_SEEN : DateBasis.PUBLISHED))
      throw new IllegalArgumentException("Incorrect dateBasis");
    if (excerpt == null || excerpt.codePointCount(0, excerpt.length()) > 280)
      throw new IllegalArgumentException("Excerpt exceeds 280 code points");
  }
}
