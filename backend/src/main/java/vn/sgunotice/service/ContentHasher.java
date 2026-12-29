package vn.sgunotice.service;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import vn.sgunotice.crawler.model.ContentState;
import vn.sgunotice.crawler.model.MediaReference;

/** Deterministic SHA-256 hash over semantic announcement fields (excluding lastSeenAt). */
public final class ContentHasher {
  private static final HexFormat HEX = HexFormat.of();

  private ContentHasher() {}

  public static String sha256Hex(
      URI canonicalUrl,
      String title,
      ContentState contentState,
      String contentText,
      Instant publishedAt,
      List<MediaReference> mediaReferences) {
    Objects.requireNonNull(canonicalUrl);
    Objects.requireNonNull(contentState);
    Objects.requireNonNull(contentText);
    Objects.requireNonNull(mediaReferences);

    StringBuilder payload = new StringBuilder(256);
    appendField(payload, "url", canonicalUrl.toString());
    appendField(payload, "title", title == null ? "" : title);
    appendField(payload, "state", contentState.name());
    appendField(payload, "content", contentText);
    appendField(payload, "published", publishedAt == null ? "" : publishedAt.toString());
    appendField(payload, "media_count", Integer.toString(mediaReferences.size()));
    for (MediaReference media : mediaReferences) {
      appendField(payload, "media_kind", media.kind().name());
      appendField(payload, "media_url", media.url().toString());
      appendField(payload, "media_alt", media.altText() == null ? "" : media.altText());
    }

    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      byte[] hash = digest.digest(payload.toString().getBytes(StandardCharsets.UTF_8));
      return HEX.formatHex(hash);
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
    }
  }

  private static void appendField(StringBuilder sb, String key, String value) {
    sb.append(key).append('=').append(value.length()).append(':').append(value).append('\n');
  }
}
