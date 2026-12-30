package vn.sgunotice.crawler.facebook;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.HexFormat;
import vn.sgunotice.crawler.model.ContentState;
import vn.sgunotice.crawler.model.SourcePost;

/** A timestamp or caption prefix never establishes that two Facebook posts are the same post. */
public final class FacebookPostIdentity {
  private FacebookPostIdentity() {}

  public static String normalizedContent(String text) {
    return text == null
        ? ""
        : Normalizer.normalize(text, Normalizer.Form.NFC).replaceAll("(?U)\\s+", " ").strip();
  }

  public static boolean isPlugin(SourcePost post) {
    return post.externalId().startsWith("plugin-");
  }

  public static boolean isLegacyPlugin(SourcePost post) {
    return post.externalId().matches("plugin-[0-9]+");
  }

  public static boolean sameCompleteContent(SourcePost a, SourcePost b) {
    if (a.externalId().equals(b.externalId())) return true;
    // Distinct real post IDs must survive even if their captions are identical.
    if (!isPlugin(a) && !isPlugin(b)) return false;
    String aPhoto = photoId(a.originalUrl()), bPhoto = photoId(b.originalUrl());
    // A photo ID identifies media, not the surrounding post/caption.
    if (aPhoto != null && bPhoto != null && !aPhoto.equals(bPhoto)) return false;
    if (a.contentState() != ContentState.PRESENT || b.contentState() != ContentState.PRESENT)
      return false;
    String content = normalizedContent(a.content());
    return !content.isEmpty() && content.equals(normalizedContent(b.content()));
  }

  public static String pluginId(URI page, SourcePost post) {
    // Include complete content and stable references, never time or array position.
    String content = normalizedContent(post.content());
    String reference = post.originalUrl().toString();
    String value =
        page
            + "\n"
            + reference.length()
            + ":"
            + reference
            + "\n"
            + content.length()
            + ":"
            + content
            + "\n"
            + post.media().stream().map(m -> m.kind().name()).sorted().toList();
    try {
      return "plugin-v2-"
          + HexFormat.of()
              .formatHex(
                  MessageDigest.getInstance("SHA-256")
                      .digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException error) {
      throw new IllegalStateException("SHA-256 unavailable", error);
    }
  }

  private static String photoId(URI uri) {
    if (!"/photo/".equals(uri.getPath()) && !"/photo.php".equals(uri.getPath())) return null;
    String query = uri.getQuery();
    if (query == null) return null;
    for (String pair : query.split("&"))
      if (pair.matches("fbid=[1-9][0-9]+")) return pair.substring(5);
    return null;
  }
}
