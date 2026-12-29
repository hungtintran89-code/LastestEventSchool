package vn.sgunotice.crawler.model;

import java.net.URI;
import java.util.Objects;

/** Reference only. No image download or OCR is performed by the contract. */
public record MediaReference(URI url, Kind kind, String altText) {
  public enum Kind {
    IMAGE,
    VIDEO,
    PDF,
    LINK
  }

  public MediaReference {
    SourcePost.requireHttps(url);
    Objects.requireNonNull(kind);
  }
}
