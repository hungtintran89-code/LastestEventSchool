package vn.sgunotice.crawler;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import vn.sgunotice.crawler.facebook.FacebookParser;
import vn.sgunotice.crawler.model.*;
import vn.sgunotice.crawler.spi.*;

class FacebookParserTest {
  static final Instant NOW = Instant.parse("2026-12-29T00:00:00Z");
  static final JsonMapper JSON = JsonMapper.builder().build();

  static String fixture(String name) throws Exception {
    try (var stream = FacebookParserTest.class.getResourceAsStream("/fixtures/" + name)) {
      return new String(Objects.requireNonNull(stream).readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  static String batch(String text) {
    return JSON.writeValueAsString(
        Map.of(
            "data",
            Map.of(
                "node",
                Map.of(
                    "__typename",
                    "Story",
                    "post_id",
                    "123",
                    "creation_time",
                    1797924619L,
                    "message",
                    Map.of("text", text)))));
  }

  @Test
  void matchesActualPythonBaselineWithoutDroppingBatchExtras() throws Exception {
    var actual = FacebookParser.parse(fixture("facebook-port.ndjson"), "Fixture.Page", NOW);
    var expected = JSON.readTree(fixture("facebook-python-expected.json"));
    assertEquals(6, actual.posts().size());
    assertEquals("synthetic-next", actual.nextCursor());
    assertEquals(SourcePage.Boundary.MORE, actual.boundary());
    assertTrue(actual.warningCodes().contains("SOURCE_WARNING"));
    for (var row : expected.path("posts")) {
      var post =
          actual.posts().stream()
              .filter(p -> p.externalId().equals(row.path("externalId").asString()))
              .findFirst()
              .orElseThrow();
      assertEquals(row.path("originalUrl").asString(), post.originalUrl().toString());
      assertEquals(row.path("content").asString(), post.content());
      assertEquals(row.path("timestamp").asLong(), post.publishedAt().getEpochSecond());
      assertEquals(PublicationPrecision.SECOND, post.publicationPrecision());
      if (row.path("explicitlyTruncated").asBoolean())
        assertEquals(ContentState.PARTIAL, post.contentState());
    }
  }

  @Test
  void sharedOriginalIsNotAnotherPostOrItsPublicationTime() throws Exception {
    var page = FacebookParser.parse(fixture("facebook-port.ndjson"), "Fixture.Page", NOW);
    assertTrue(page.posts().stream().noneMatch(p -> p.externalId().equals("999")));
    var share =
        page.posts().stream().filter(p -> p.externalId().equals("101")).findFirst().orElseThrow();
    assertEquals(1797924619L, share.publishedAt().getEpochSecond());
    assertTrue(share.content().contains("[nội dung bài được chia sẻ]"));
  }

  @Test
  void imageOnlySurvivesWithoutInventedCaptionAndVideoIsTyped() throws Exception {
    var page = FacebookParser.parse(fixture("facebook-port.ndjson"), "Fixture.Page", NOW);
    var image =
        page.posts().stream().filter(p -> p.externalId().equals("102")).findFirst().orElseThrow();
    assertEquals(ContentState.NO_CAPTION, image.contentState());
    assertEquals("", image.content());
    assertEquals(MediaReference.Kind.IMAGE, image.media().getFirst().kind());
    var video =
        page.posts().stream().filter(p -> p.externalId().equals("103")).findFirst().orElseThrow();
    assertEquals(MediaReference.Kind.VIDEO, video.media().getFirst().kind());
  }

  @Test
  void bracesQuotesAndAnticsrfMarkerInsideTextRemainIntact() throws Exception {
    String text = "{ } \" \\ for (;;);\nDòng hai";
    var page = FacebookParser.parse("for (;;);" + batch(text), "Fixture.Page", NOW);
    assertEquals(text, page.posts().getFirst().content());
  }

  @Test
  void malformedFatalOrUnrecognizedResponsesAreNotEmptySuccess() {
    for (String raw :
        List.of(
            "",
            "{\"data\":",
            "{\"data\":{\"viewer\":null}}",
            "{\"error\":123}",
            "{\"errors\":[{\"severity\":\"ERROR\"}],\"data\":{}}",
            "{\"errors\":{}}",
            "[1]")) {
      assertThrows(
          SourceAccessException.class, () -> FacebookParser.parse(raw, "Fixture.Page", NOW), raw);
    }
  }

  @Test
  void explicitlyEmptyConnectionIsRecognized() throws Exception {
    var page =
        FacebookParser.parse(
            "{\"data\":{\"node\":{\"timeline_list_feed_units\":{\"edges\":[],\"page_info\":{\"has_next_page\":false}}}}}",
            "Fixture.Page",
            NOW);
    assertTrue(page.posts().isEmpty());
    assertEquals(SourcePage.Boundary.END_REPORTED, page.boundary());
  }

  @Test
  void missingDateIsRetainedAndLabeledUnknown() throws Exception {
    var node = (tools.jackson.databind.node.ObjectNode) JSON.readTree(batch("content"));
    ((tools.jackson.databind.node.ObjectNode) node.path("data").path("node"))
        .remove("creation_time");
    var page = FacebookParser.parse(node.toString(), "Fixture.Page", NOW);
    assertNull(page.posts().getFirst().publishedAt());
    assertEquals(PublicationPrecision.UNKNOWN, page.posts().getFirst().publicationPrecision());
    assertTrue(page.warningCodes().contains("MISSING_PUBLISHED_AT"));
    assertEquals(SourcePage.Boundary.UNKNOWN, page.boundary());
  }

  @Test
  void duplicateSharedTextIsNotRepeated() throws Exception {
    var node =
        (tools.jackson.databind.node.ObjectNode) JSON.readTree(batch("lời dẫn\nThông tin gốc"));
    ((tools.jackson.databind.node.ObjectNode) node.path("data").path("node"))
        .set("attached_story", JSON.readTree("{\"message\":{\"text\":\"Thông tin gốc\"}}"));
    assertEquals(
        "lời dẫn\nThông tin gốc",
        FacebookParser.parse(node.toString(), "Fixture.Page", NOW).posts().getFirst().content());
  }

  @Test
  void htmlIsParsedInertlyAndPageResolverRequiresUnambiguousIdentity() throws Exception {
    String html =
        "<script>throw new Error('must not execute')</script><script type=application/json>"
            + JSON.readTree(batch("safe")).path("data")
            + "</script>";
    assertEquals(
        "safe", FacebookParser.embedded(html, "Fixture.Page", NOW).posts().getFirst().content());
    assertEquals(
        "222",
        FacebookParser.resolvePageId(
            "<script type=application/json>{\"viewer\":{\"userID\":\"111\"},\"page\":{\"userVanity\":\"Fixture.Page\",\"userID\":\"222\"}}</script>",
            "Fixture.Page"));
    assertThrows(
        SourceAccessException.class,
        () ->
            FacebookParser.resolvePageId(
                "<meta property=al:android:url content=fb://profile/111><meta property=al:ios:url content=fb://profile/222>",
                "Fixture.Page"));
  }

  @Test
  void rotatingPfbidAliasesCannotChangeTheCanonicalPostLinkOrMediaReference() throws Exception {
    var first = (tools.jackson.databind.node.ObjectNode) JSON.readTree(batch("same caption"));
    var node = (tools.jackson.databind.node.ObjectNode) first.path("data").path("node");
    node.put("url", "https://www.facebook.com/Fixture.Page/posts/pfbidFirst");
    var a = FacebookParser.parse(first.toString(), "Fixture.Page", NOW).posts().getFirst();
    node.put("url", "https://www.facebook.com/Fixture.Page/posts/pfbidRotated");
    var b = FacebookParser.parse(first.toString(), "Fixture.Page", NOW).posts().getFirst();
    assertEquals(a, b);
    assertEquals("https://www.facebook.com/Fixture.Page/posts/123", b.originalUrl().toString());
  }

  @Test
  void depthAndSizeBudgetsRejectHostilePayloads() {
    assertThrows(
        SourceAccessException.class,
        () -> FacebookParser.documents("[".repeat(65) + "]".repeat(65)));
    assertThrows(
        SourceAccessException.class,
        () -> FacebookParser.documents(" ".repeat(5 * 1024 * 1024 + 1)));
  }

  @Test
  void pagePluginKeepsDifferentPostsAtTheSameSecondAndStableIdsWhenOrderChanges() {
    String a = "{\"message\":\"Nội dung bài thứ nhất\",\"createdTime\":1797924619}";
    String b = "{\"message\":\"Nội dung bài thứ hai\",\"createdTime\":1797924619}";
    var url = java.net.URI.create("https://www.facebook.com/Fixture.Page");
    var posts =
        FacebookParser.parsePagePlugin(
            "<script>{\"timelinePosts\":[" + a + "," + b + "]}</script>", url, NOW);
    assertEquals(2, posts.size());
    assertNotEquals(posts.get(0).externalId(), posts.get(1).externalId());
    var reversed =
        FacebookParser.parsePagePlugin(
            "<script>{\"timelinePosts\":[" + b + "," + a + "]}</script>", url, NOW);
    assertEquals(posts.get(0).externalId(), reversed.get(1).externalId());
    assertEquals(posts.get(1).externalId(), reversed.get(0).externalId());
  }

  @Test
  void parsePagePluginExtractsMissingPostsWithPhotoLinkAndAttachedStoryInertly() {
    String pluginHtml =
        """
        <html><body><script>
        {"pageName":"Demo","timelinePosts":[
          {"message":"Bài 1 có ảnh","createdTime":1797924619,"attachmentType":"photo",
           "photoURL":"https://scontent.fna.fbcdn.net/v/t39.30808-6/981176353_1694878352425710_44854411350489_n.jpg",
           "albumPhotoURLs":null,"attachedStory":null},
          {"message":"Lời dẫn share","createdTime":1797924000,"attachmentType":"none",
           "photoURL":null,"albumPhotoURLs":null,
           "attachedStory":{"message":"Nội dung gốc được chia sẻ"}},
          {"message":"","createdTime":1797923000,"attachmentType":"photo",
           "photoURL":null,"albumPhotoURLs":["https://scontent.fna.fbcdn.net/v/t39.30808-6/111111_1834784288651894_999999_n.jpg"],
           "attachedStory":null}
        ]}
        </script></body></html>
        """;
    var pageUrl = java.net.URI.create("https://www.facebook.com/Fixture.Page");
    var posts = FacebookParser.parsePagePlugin(pluginHtml, pageUrl, NOW);
    assertEquals(3, posts.size());
    assertTrue(posts.get(0).externalId().matches("plugin-v2-[0-9a-f]{64}"));
    assertEquals(
        "https://www.facebook.com/photo/?fbid=1694878352425710",
        posts.get(0).originalUrl().toString());
    assertEquals(ContentState.PRESENT, posts.get(0).contentState());
    assertTrue(posts.get(1).content().contains("[nội dung bài được chia sẻ]"));
    assertEquals(pageUrl, posts.get(1).originalUrl());
    assertEquals(ContentState.NO_CAPTION, posts.get(2).contentState());
    assertEquals(
        "https://www.facebook.com/photo/?fbid=1834784288651894",
        posts.get(2).originalUrl().toString());
    assertTrue(FacebookParser.parsePagePlugin("<html>no plugin</html>", pageUrl, NOW).isEmpty());
  }
}
