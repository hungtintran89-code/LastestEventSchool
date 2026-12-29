package vn.sgunotice.crawler.facebook;

import java.net.URI;
import java.util.*;
import vn.sgunotice.crawler.spi.SourceAccessException;
import vn.sgunotice.crawler.transport.SafeHttpTransport;

/** Canonical public Page address only; never an arbitrary fetch URL. */
public record FacebookPageAddress(URI url, String handle) {
  private static final Set<String> RESERVED =
      Set.of(
          "groups",
          "events",
          "watch",
          "marketplace",
          "reel",
          "reels",
          "share",
          "login",
          "checkpoint",
          "settings",
          "home.php",
          "story.php",
          "permalink.php",
          "photo.php",
          "photos",
          "posts",
          "api");

  public static FacebookPageAddress parse(URI input) throws SourceAccessException {
    SafeHttpTransport.validateUri(input);
    if (!Set.of("facebook.com", "www.facebook.com", "web.facebook.com")
        .contains(input.getHost().toLowerCase(Locale.ROOT))) throw invalid();
    String path = input.getPath().replaceFirst("^/", "").replaceFirst("/$", "");
    if (path.equals("profile.php")) {
      String query = input.getRawQuery();
      if (query == null || !query.matches("id=[1-9][0-9]{0,49}")) throw invalid();
      path = query.substring(3);
    } else if (input.getRawQuery() != null) throw invalid();
    if (!path.matches("[A-Za-z0-9][A-Za-z0-9.]{0,99}")
        || RESERVED.contains(path.toLowerCase(Locale.ROOT))) throw invalid();
    return new FacebookPageAddress(URI.create("https://www.facebook.com/" + path), path);
  }

  private static SourceAccessException invalid() {
    return new SourceAccessException(SourceAccessException.Code.INVALID_RESPONSE);
  }
}
