package vn.sgunotice.crawler.spi;

import java.net.URI;
import java.util.Objects;
import java.util.UUID;
import vn.sgunotice.crawler.model.SourceKind;
import vn.sgunotice.crawler.model.SourcePost;

/** pageSize is a request hint; adapters must preserve extra posts returned by a source. */
public record SourceRequest(
    UUID sourceId, SourceKind kind, URI url, String cursor, int pageSize, String externalSourceId) {
  public SourceRequest(UUID sourceId, SourceKind kind, URI url, String cursor, int pageSize) {
    this(sourceId, kind, url, cursor, pageSize, null);
  }

  public SourceRequest {
    Objects.requireNonNull(sourceId);
    Objects.requireNonNull(kind);
    SourcePost.requireHttps(url);
    if (pageSize < 1 || pageSize > 100)
      throw new IllegalArgumentException("pageSize must be 1..100");
    if (cursor != null && cursor.isBlank()) throw new IllegalArgumentException("Empty cursor");
    if (externalSourceId != null
        && (!externalSourceId.matches("[1-9][0-9]{0,49}") || kind != SourceKind.FACEBOOK_PAGE))
      throw new IllegalArgumentException("Invalid external source ID");
  }
}
