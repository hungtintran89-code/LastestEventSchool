package vn.sgunotice.crawler;

import static org.junit.jupiter.api.Assertions.*;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import vn.sgunotice.crawler.facebook.FacebookPostIdentity;
import vn.sgunotice.crawler.model.*;

class FacebookPostIdentityTest {
  static final Instant NOW = Instant.parse("2026-12-30T00:00:00Z");

  static SourcePost post(String id, String text, Instant published, ContentState state) {
    return new SourcePost(
        id,
        URI.create("https://www.facebook.com/Demo/posts/123"),
        null,
        text,
        state,
        published,
        NOW,
        List.of());
  }

  @Test
  void exactContentMatchesDespiteDifferentOrMissingTimesAndNormalizesWhitespaceAndUnicode() {
    var graph = post("123", "Thông báo\n mới", NOW, ContentState.PRESENT);
    var plugin = post("plugin-v2-demo", " Thông báo mới ", null, ContentState.PRESENT);
    assertTrue(FacebookPostIdentity.sameCompleteContent(graph, plugin));
    assertEquals(
        FacebookPostIdentity.pluginId(graph.originalUrl(), graph),
        FacebookPostIdentity.pluginId(graph.originalUrl(), plugin));
  }

  @Test
  void sharedPrefixEmptyPartialAndDifferentRealIdsAreNeverContentAliases() {
    String opening = "Nội dung mở đầu giống nhau nhưng thông báo khác: ".repeat(4);
    assertFalse(
        FacebookPostIdentity.sameCompleteContent(
            post("123", opening + "A", NOW, ContentState.PRESENT),
            post("plugin-v2-demo", opening + "B", NOW, ContentState.PRESENT)));
    assertFalse(
        FacebookPostIdentity.sameCompleteContent(
            post("123", "", NOW, ContentState.NO_CAPTION),
            post("plugin-v2-demo", "", NOW, ContentState.NO_CAPTION)));
    assertFalse(
        FacebookPostIdentity.sameCompleteContent(
            post("123", "same text", NOW, ContentState.PARTIAL),
            post("plugin-v2-demo", "same text", NOW, ContentState.PRESENT)));
    assertFalse(
        FacebookPostIdentity.sameCompleteContent(
            post("123", "same text", NOW, ContentState.PRESENT),
            post("124", "same text", NOW, ContentState.PRESENT)));
  }

  @Test
  void theSamePhotoWithDifferentCaptionsDoesNotEstablishPostIdentity() {
    var photo = URI.create("https://www.facebook.com/photo/?fbid=1111111111");
    var a =
        new SourcePost(
            "plugin-legacy", photo, null, "Thông báo A", ContentState.PRESENT, NOW, NOW, List.of());
    var b =
        new SourcePost(
            "plugin-v2-new", photo, null, "Thông báo B", ContentState.PRESENT, NOW, NOW, List.of());
    assertFalse(FacebookPostIdentity.sameCompleteContent(a, b));
  }

  @Test
  void differentPhotoIdsRemainDistinctEvenWithoutCaptions() {
    var a =
        new SourcePost(
            "plugin-a",
            URI.create("https://www.facebook.com/photo/?fbid=1111111111"),
            null,
            "",
            ContentState.NO_CAPTION,
            NOW,
            NOW,
            List.of());
    var b =
        new SourcePost(
            "plugin-b",
            URI.create("https://www.facebook.com/photo/?fbid=2222222222"),
            null,
            "",
            ContentState.NO_CAPTION,
            NOW,
            NOW,
            List.of());
    assertFalse(FacebookPostIdentity.sameCompleteContent(a, b));
    assertNotEquals(
        FacebookPostIdentity.pluginId(a.originalUrl(), a),
        FacebookPostIdentity.pluginId(a.originalUrl(), b));
  }
}
