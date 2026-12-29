package vn.sgunotice.crawler;

import static org.junit.jupiter.api.Assertions.*;

import java.net.URI;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import vn.sgunotice.crawler.model.*;
import vn.sgunotice.crawler.spi.*;
import vn.sgunotice.crawler.transport.HttpTransport;
import vn.sgunotice.crawler.website.SguWebsiteAdapter;

class WebsiteAdapterTest {
  static final URI CTSV = URI.create("https://ctsv.sgu.edu.vn/"),
      FIT = URI.create("https://fit.sgu.edu.vn/site/");
  static final Clock CLOCK = Clock.fixed(FacebookParserTest.NOW, ZoneOffset.UTC);

  static SourceRequest request(URI url, String cursor) {
    return new SourceRequest(UUID.randomUUID(), SourceKind.WEBSITE, url, cursor, 5);
  }

  static HttpTransport.Response response(URI url, String html) {
    return new HttpTransport.Response(
        url,
        200,
        "text/html; charset=utf-8",
        html.getBytes(java.nio.charset.StandardCharsets.UTF_8));
  }

  @Test
  void realCtsvRowsPreserveExtrasDatesAndPdfReferences() throws Exception {
    var page =
        SguWebsiteAdapter.parse(
            FacebookParserTest.fixture("ctsv-public-rows.html"), CTSV, CLOCK.instant());
    assertTrue(page.posts().size() >= 10);
    assertNotNull(page.nextCursor());
    assertEquals(Instant.parse("2026-12-08T17:00:00Z"), page.posts().getFirst().publishedAt());
    for (var p : page.posts()) {
      assertEquals(PublicationPrecision.DAY, p.publicationPrecision());
      assertEquals(ContentState.UNAVAILABLE, p.contentState());
      if (p.originalUrl().getPath().endsWith(".pdf"))
        assertEquals(MediaReference.Kind.PDF, p.media().getFirst().kind());
    }
    assertTrue(page.warningCodes().contains("PDF_CONTENT_NOT_FETCHED"));
    for (int i = 1; i < page.posts().size(); i++)
      assertFalse(page.posts().get(i).publishedAt().isAfter(page.posts().get(i - 1).publishedAt()));
  }

  @Test
  void dateComesFromPublicationLabelNotDateInTitle() throws Exception {
    var page =
        SguWebsiteAdapter.parse(
            "<div class=vb16xanh><a class=lkvb1 href=data/a.pdf>Hạn đăng ký 20/12/2026</a><div class=vb14xanh>- Ngày 2/12/2026</div></div>",
            CTSV,
            CLOCK.instant());
    assertEquals(Instant.parse("2026-12-01T17:00:00Z"), page.posts().getFirst().publishedAt());
  }

  @Test
  void invalidOrMissingDateRemainsUnknown() throws Exception {
    var page =
        SguWebsiteAdapter.parse(
            "<div class=vb16xanh><a class=lkvb1 href=data/a.pdf>Test</a><div class=vb14xanh>- Ngày 30/02/2026</div></div>",
            CTSV,
            CLOCK.instant());
    assertNull(page.posts().getFirst().publishedAt());
    assertEquals(PublicationPrecision.UNKNOWN, page.posts().getFirst().publicationPrecision());
    assertTrue(page.warningCodes().contains("INVALID_PUBLISHED_AT"));
  }

  @Test
  void pdfIsNotDownloadedAndDuplicateLinksAreNotRepeated() throws Exception {
    List<URI> calls = new ArrayList<>();
    String html = FacebookParserTest.fixture("ctsv-public-rows.html");
    var adapter =
        new SguWebsiteAdapter(
            (method, uri, headers, body) -> {
              calls.add(uri);
              return response(uri, html);
            },
            CLOCK);
    var page = adapter.fetch(request(CTSV, null));
    assertEquals(CTSV, calls.getFirst());
    assertTrue(calls.stream().noneMatch(u -> u.getPath().endsWith(".pdf")));
    assertTrue(calls.size() <= 6);
    assertEquals(
        page.posts().size(), page.posts().stream().map(SourcePost::externalId).distinct().count());
  }

  @Test
  void realFitWidgetHasDatesAndFullDetailForNewestPosts() throws Exception {
    String home = FacebookParserTest.fixture("fit-public-rows.html"),
        detail = FacebookParserTest.fixture("fit-public-detail.html");
    var parsed = SguWebsiteAdapter.parse(home, FIT, CLOCK.instant());
    assertTrue(parsed.posts().size() >= 10);
    assertEquals(Instant.parse("2026-12-24T17:00:00Z"), parsed.posts().getFirst().publishedAt());
    assertEquals(PublicationPrecision.DAY, parsed.posts().getFirst().publicationPrecision());
    assertNotNull(parsed.nextCursor());
    var adapter =
        new SguWebsiteAdapter(
            (a, url, c, d) -> response(url, url.equals(FIT) ? home : detail), CLOCK);
    var page = adapter.fetch(request(FIT, null));
    assertTrue(page.posts().getFirst().content().contains("khóa 26"));
    assertEquals(ContentState.PRESENT, page.posts().getFirst().contentState());
    assertFalse(page.posts().getFirst().media().isEmpty());
    assertEquals(MediaReference.Kind.LINK, page.posts().getFirst().media().getFirst().kind());
  }

  @Test
  void imageOnlyHtmlDetailKeepsReferenceWithoutExecutingOrDownloadingImage() throws Exception {
    List<URI> calls = new ArrayList<>();
    var adapter =
        new SguWebsiteAdapter(
            (a, url, c, d) -> {
              calls.add(url);
              return response(
                  url,
                  url.equals(FIT)
                      ? "<article><h2><a href='/site/a/'>Image announcement</a></h2></article>"
                      : "<article><div class=entry-content><img src=/site/wp-content/uploads/a.png></div></article>");
            },
            CLOCK);
    var post = adapter.fetch(request(FIT, null)).posts().getFirst();
    assertEquals(ContentState.NO_CAPTION, post.contentState());
    assertEquals("", post.content());
    assertEquals(1, post.media().size());
    assertEquals(2, calls.size());
    assertTrue(calls.stream().noneMatch(u -> u.getPath().endsWith(".png")));
  }

  @Test
  void ctsvHtmlDetailUsesItsVerifiedContentContainer() throws Exception {
    var adapter =
        new SguWebsiteAdapter(
            (method, uri, headers, body) ->
                response(
                    uri,
                    uri.equals(CTSV)
                        ? "<div class=vb16xanh><a class=lkvb1 href=data/tbcdcs/tbcdcs10.php>Title</a><div class=vb14xanh>- Ngày 25/12/2025</div></div>"
                        : "<header>Banner excluded</header><section class='container content'><div class=row>Student instructions<script>Never execute</script></div></section><footer>Footer excluded</footer>"),
            CLOCK);
    var post = adapter.fetch(request(CTSV, null)).posts().getFirst();
    assertEquals(ContentState.PRESENT, post.contentState());
    assertEquals("Student instructions", post.content());
  }

  @Test
  void wordpressExcerptIsEnrichedFromArticleWithoutExecutingMarkup() throws Exception {
    List<URI> calls = new ArrayList<>();
    var adapter =
        new SguWebsiteAdapter(
            (method, uri, headers, body) -> {
              calls.add(uri);
              return response(
                  uri,
                  uri.equals(FIT)
                      ? "<article><h2><a href=/site/a/>Title</a></h2><time datetime='2026-12-20T08:00:00+07:00'></time><div class=entry-summary>Short</div></article>"
                      : "<article><div class=entry-content>Full article<script>fetch('https://evil.example')</script><form>secret form</form></div></article>");
            },
            CLOCK);
    var post = adapter.fetch(request(FIT, null)).posts().getFirst();
    assertEquals(2, calls.size());
    assertEquals(ContentState.PRESENT, post.contentState());
    assertEquals("Full article", post.content());
    assertEquals(Instant.parse("2026-12-20T01:00:00Z"), post.publishedAt());
  }

  @Test
  void challengeEmptyAndWrongSiteCannotBecomeSuccessfulEmptyFeed() {
    assertEquals(
        SourceAccessException.Code.BLOCKED,
        assertThrows(
                SourceAccessException.class,
                () -> SguWebsiteAdapter.parse("<title>Just a moment</title>", FIT, CLOCK.instant()))
            .code());
    assertThrows(
        SourceAccessException.class,
        () -> SguWebsiteAdapter.parse("<html>Nothing</html>", CTSV, CLOCK.instant()));
    for (String url :
        List.of(
            "https://evil.example/",
            "https://ctsv.sgu.edu.vn/login.php",
            "https://fit.sgu.edu.vn/admin/"))
      assertThrows(
          SourceAccessException.class, () -> SguWebsiteAdapter.validateSite(URI.create(url)));
  }

  @Test
  void cursorRejectsCrossHostAndMalformedStateBeforeRequest() {
    var adapter =
        new SguWebsiteAdapter(
            (a, b, c, d) -> {
              fail("Must not request network");
              return null;
            },
            CLOCK);
    String cursor =
        Base64.getUrlEncoder()
            .encodeToString(
                "{\"v\":1,\"pending\":[\"https://www.facebook.com/\"],\"visited\":[]}"
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8));
    assertThrows(SourceAccessException.class, () -> adapter.fetch(request(CTSV, cursor)));
    assertThrows(SourceAccessException.class, () -> adapter.fetch(request(CTSV, "bad")));
  }

  @Test
  void detailTimeoutPreservesListAndMarksUncertainty() throws Exception {
    var adapter =
        new SguWebsiteAdapter(
            (method, uri, headers, body) -> {
              if (!uri.equals(FIT))
                throw new SourceAccessException(SourceAccessException.Code.TIMEOUT);
              return response(
                  uri,
                  "<article><h2><a href=/site/a/>Title</a></h2><div class=entry-summary>Short</div></article>");
            },
            CLOCK);
    var page = adapter.fetch(request(FIT, null));
    assertEquals(1, page.posts().size());
    assertEquals("Short", page.posts().getFirst().content());
    assertEquals(SourcePage.Boundary.UNKNOWN, page.boundary());
    assertTrue(page.warningCodes().contains("DETAIL_TIMEOUT"));
  }
}
