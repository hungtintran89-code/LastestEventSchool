package vn.sgunotice.crawler.model;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/** Normalized observation. Null publishedAt means unknown, never a fabricated date. */
public record SourcePost(
    String externalId,
    URI originalUrl,
    String title,
    String content,
    ContentState contentState,
    Instant publishedAt,
    Instant observedAt,
    List<MediaReference> media,
    PublicationPrecision publicationPrecision) {
  public SourcePost(
      String externalId,
      java.net.URI originalUrl,
      String title,
      String content,
      ContentState contentState,
      java.time.Instant publishedAt,
      java.time.Instant observedAt,
      List<MediaReference> media) {
    this(
        externalId,
        originalUrl,
        title,
        content,
        contentState,
        publishedAt,
        observedAt,
        media,
        publishedAt == null ? PublicationPrecision.UNKNOWN : PublicationPrecision.SECOND);
  }

  public SourcePost {
    publicationPrecision =
        publicationPrecision == null
            ? (publishedAt == null ? PublicationPrecision.UNKNOWN : PublicationPrecision.SECOND)
            : publicationPrecision;
    if ((publishedAt == null) != (publicationPrecision == PublicationPrecision.UNKNOWN))
      throw new IllegalArgumentException("Date precision does not match value");
    if (externalId == null || externalId.isBlank() || externalId.length() > 256)
      throw new IllegalArgumentException("Invalid external ID");
    requireHttps(originalUrl);
    Objects.requireNonNull(content);
    Objects.requireNonNull(contentState);
    Objects.requireNonNull(observedAt);
    media = List.copyOf(media);
    if ((contentState == ContentState.PRESENT || contentState == ContentState.PARTIAL)
        && content.isBlank())
      throw new IllegalArgumentException("Content required for readable state");
    if ((contentState == ContentState.NO_CAPTION || contentState == ContentState.UNAVAILABLE)
        && !content.isEmpty()) throw new IllegalArgumentException("Inconsistent content state");
  }

  public static void requireHttps(URI value) {
    if (value == null
        || !"https".equalsIgnoreCase(value.getScheme())
        || value.getHost() == null
        || value.getUserInfo() != null)
      throw new IllegalArgumentException("Expected HTTPS URL without credentials");
  }
}
