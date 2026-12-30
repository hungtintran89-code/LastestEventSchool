package vn.sgunotice.crawler;

import static org.junit.jupiter.api.Assertions.*;

import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import vn.sgunotice.crawler.facebook.FacebookAdapter;
import vn.sgunotice.crawler.model.SourceKind;
import vn.sgunotice.crawler.spi.*;

class FacebookAdapterTest {
  @Test
  void resolvesAnAdditionalPublicPageWithoutHardcodedCatalogAndCachesIdentity() throws Exception {
    List<String> calls = new ArrayList<>();
    var adapter =
        new FacebookAdapter(
            (method, uri, headers, body) -> {
              calls.add(method);
              if (method.equals("GET"))
                return WebsiteAdapterTest.response(
                    uri, "<meta property='al:android:url' content='fb://profile/222'>");
              assertEquals(
                  "222",
                  JsonMapper.builder()
                      .build()
                      .readTree(form(body).get("variables"))
                      .path("id")
                      .asString());
              return WebsiteAdapterTest.response(
                  uri, FacebookParserTest.batch("Additional faculty"));
            },
            CLOCK,
            "28591463417151325");
    var request =
        new SourceRequest(
            UUID.randomUUID(),
            SourceKind.FACEBOOK_PAGE,
            URI.create("https://web.facebook.com/Another.Faculty"),
            null,
            5);
    assertEquals(
        "https://www.facebook.com/222/posts/123",
        adapter.fetch(request).posts().getFirst().originalUrl().toString());
    adapter.fetch(request);
    assertEquals(List.of("GET", "POST", "POST"), calls);
  }

  @Test
  void normalizesNumericProfilePageButRejectsGroupsAndNonPageRoutes() throws Exception {
    assertEquals(
        "https://www.facebook.com/222",
        vn.sgunotice.crawler.facebook.FacebookPageAddress.parse(
                URI.create("https://web.facebook.com/profile.php?id=222"))
            .url()
            .toString());
    for (String url :
        List.of(
            "https://www.facebook.com/groups/222",
            "https://www.facebook.com/page/posts/222",
            "https://www.facebook.com/events/222",
            "https://www.facebook.com/profile.php?id=222&token=secret",
            "https://evil.example/page"))
      assertThrows(
          SourceAccessException.class,
          () -> vn.sgunotice.crawler.facebook.FacebookPageAddress.parse(URI.create(url)));
  }

  static final URI URL = URI.create("https://www.facebook.com/TruongDaihocSaiGon.SGU");
  static final Clock CLOCK = Clock.fixed(FacebookParserTest.NOW, ZoneOffset.UTC);

  static SourceRequest request(String cursor) {
    return new SourceRequest(
        UUID.randomUUID(), SourceKind.FACEBOOK_PAGE, URL, cursor, 5, "100068228343950");
  }

  static Map<String, String> form(byte[] bytes) {
    Map<String, String> result = new HashMap<>();
    for (String pair : new String(bytes, StandardCharsets.UTF_8).split("&")) {
      String[] parts = pair.split("=", 2);
      result.put(
          URLDecoder.decode(parts[0], StandardCharsets.UTF_8),
          URLDecoder.decode(parts[1], StandardCharsets.UTF_8));
    }
    return result;
  }

  @Test
  void protocolMatchesReviewedBaselineAndContainsNoPersonalCredentials() throws Exception {
    var fields = form(FacebookAdapter.payload("100068228343950", null, 5, "28591463417151325"));
    assertEquals("0", fields.get("__user"));
    assertEquals("", fields.get("fb_dtsg"));
    assertEquals("0", fields.get("av"));
    assertEquals("28591463417151325", fields.get("doc_id"));
    var vars = JsonMapper.builder().build().readTree(fields.get("variables"));
    assertEquals(5, vars.path("count").asInt());
    assertTrue(vars.path("cursor").isNull());
    assertTrue(
        vars.path("__relay_internal__pv__StoriesShouldIncludeFbNotesrelayprovider").asBoolean());
    assertEquals("100068228343950", vars.path("id").asString());
  }

  @Test
  void partialDetailFailureKeepsAllBatchExtrasAndContinuation() throws Exception {
    String raw = FacebookParserTest.fixture("facebook-port.ndjson");
    List<String> methods = new ArrayList<>();
    var adapter =
        new FacebookAdapter(
            (method, uri, headers, body) -> {
              methods.add(method);
              if (method.equals("GET"))
                throw new SourceAccessException(SourceAccessException.Code.BLOCKED);
              assertEquals("https://www.facebook.com/api/graphql/", uri.toString());
              assertFalse(headers.containsKey("Cookie"));
              return WebsiteAdapterTest.response(uri, raw);
            },
            CLOCK,
            "28591463417151325");
    var page = adapter.fetch(request(null));
    assertEquals(6, page.posts().size());
    assertNotNull(page.nextCursor());
    assertEquals(SourcePage.Boundary.UNKNOWN, page.boundary());
    assertEquals(List.of("POST", "GET"), methods);
    assertTrue(page.warningCodes().contains("DETAIL_BLOCKED"));
  }

  @Test
  void continuationIsBoundToTheRequestedPage() throws Exception {
    List<String> after = new ArrayList<>();
    var adapter =
        new FacebookAdapter(
            (method, uri, headers, body) -> {
              var vars = JsonMapper.builder().build().readTree(form(body).get("variables"));
              after.add(vars.path("cursor").isNull() ? null : vars.path("cursor").asString());
              return WebsiteAdapterTest.response(
                  uri,
                  FacebookParserTest.batch("safe")
                      .replace(
                          "\"data\":{",
                          "\"data\":{\"page_info\":{\"end_cursor\":\"next\",\"has_next_page\":true},"));
            },
            CLOCK,
            "28591463417151325");
    String cursor = adapter.fetch(request(null)).nextCursor();
    assertNotNull(cursor);
    adapter.fetch(request(cursor));
    assertEquals(Arrays.asList(null, "next"), after);
    var other =
        new SourceRequest(
            UUID.randomUUID(),
            SourceKind.FACEBOOK_PAGE,
            URI.create("https://www.facebook.com/TuoitrekhoaCongngheThongtinSGU"),
            cursor,
            5,
            "100057106853723");
    assertThrows(SourceAccessException.class, () -> adapter.fetch(other));
    assertEquals(2, after.size());
  }

  @Test
  void sourceFailureIsPropagatedForCallerToKeepEarlierBatches() {
    var adapter =
        new FacebookAdapter(
            (a, b, c, d) -> {
              throw new SourceAccessException(SourceAccessException.Code.RATE_LIMITED);
            },
            CLOCK,
            "28591463417151325");
    assertEquals(
        SourceAccessException.Code.RATE_LIMITED,
        assertThrows(SourceAccessException.class, () -> adapter.fetch(request(null))).code());
  }

  @Test
  void malformedCursorAndUnapprovedPageCannotCauseRequests() {
    var adapter =
        new FacebookAdapter(
            (a, b, c, d) -> {
              fail("No network permitted");
              return null;
            },
            CLOCK,
            "28591463417151325");
    assertThrows(SourceAccessException.class, () -> adapter.fetch(request("bad")));
    assertThrows(
        SourceAccessException.class,
        () ->
            adapter.fetch(
                new SourceRequest(
                    UUID.randomUUID(),
                    SourceKind.FACEBOOK_PAGE,
                    URI.create("https://www.facebook.com/groups/123"),
                    null,
                    5)));
  }

  @Test
  void pagePluginNeverDropsDifferentContentAtSameOrNearbySecondOrWithSameOpening()
      throws Exception {
    String opening = "Thông báo chung dành cho tất cả các bạn sinh viên trong khoa: ".repeat(2);
    String graphqlText = opening + "Nội dung riêng của bài A";
    String plugin =
        "<script>{\"timelinePosts\":["
            + "{\"message\":\"Bài B đăng cùng giây nhưng khác nội dung\",\"createdTime\":1797924619},"
            + "{\"message\":\"Bài C đăng gần giây nhưng khác nội dung\",\"createdTime\":1797924620},"
            + "{\"message\":\""
            + opening
            + "Nội dung riêng của bài D\",\"createdTime\":1797924700}"
            + "]}</script>";
    var adapter =
        new FacebookAdapter(
            (method, uri, headers, body) ->
                WebsiteAdapterTest.response(
                    uri, method.equals("POST") ? FacebookParserTest.batch(graphqlText) : plugin),
            CLOCK,
            "28591463417151325",
            true);
    var page = adapter.fetch(request(null));
    assertEquals(4, page.posts().size());
    assertEquals(4, page.posts().stream().map(p -> p.externalId()).distinct().count());
  }

  @Test
  void pagePluginSupplementRecoversOmittedPostsDeduplicatesOverlapsAndSurvivesFailure()
      throws Exception {
    String pluginHtml =
        """
        <script>{"timelinePosts":[
          {"message":"Bài mới GraphQL bỏ sót","createdTime":1797925000,"attachmentType":"photo",
           "photoURL":"https://scontent.fbcdn.net/v/t39/123456_1834784288651894_999999_n.jpg"},
          {"message":"Bài trùng GraphQL","createdTime":1797924619,"attachmentType":"none"}
        ]}</script>
        """;
    var adapter =
        new FacebookAdapter(
            (method, uri, headers, body) -> {
              if (method.equals("GET") && uri.getPath().equals("/plugins/page.php")) {
                return WebsiteAdapterTest.response(uri, pluginHtml);
              }
              return WebsiteAdapterTest.response(
                  uri, FacebookParserTest.batch("Bài trùng GraphQL"));
            },
            CLOCK,
            "28591463417151325",
            true);
    var page = adapter.fetch(request(null));
    assertEquals(2, page.posts().size());
    assertTrue(page.posts().get(0).externalId().matches("plugin-v2-[0-9a-f]{64}"));
    assertEquals("123", page.posts().get(1).externalId());
    assertEquals(
        "https://www.facebook.com/100068228343950/posts/123",
        page.posts().get(1).originalUrl().toString());

    // Plugin HTTP failure must never fail GraphQL collection
    var resilient =
        new FacebookAdapter(
            (method, uri, headers, body) -> {
              if (method.equals("GET") && uri.getPath().equals("/plugins/page.php")) {
                throw new SourceAccessException(SourceAccessException.Code.BLOCKED);
              }
              return WebsiteAdapterTest.response(uri, FacebookParserTest.batch("Only GraphQL"));
            },
            CLOCK,
            "28591463417151325",
            true);
    var fallbackPage = resilient.fetch(request(null));
    assertEquals(1, fallbackPage.posts().size());
    assertEquals("123", fallbackPage.posts().getFirst().externalId());
  }
}
