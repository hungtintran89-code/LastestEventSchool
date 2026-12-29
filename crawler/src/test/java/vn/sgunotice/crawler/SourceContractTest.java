package vn.sgunotice.crawler;

import static org.junit.jupiter.api.Assertions.*;

import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.sgunotice.crawler.model.*;
import vn.sgunotice.crawler.spi.*;

class SourceContractTest {
  @Test
  void oldEightArgumentAndJsonRecordsRemainCompatibleWithDatePrecision() {
    var mapper = tools.jackson.databind.json.JsonMapper.builder().build();
    var old = post();
    assertEquals(PublicationPrecision.UNKNOWN, old.publicationPrecision());
    var json = (tools.jackson.databind.node.ObjectNode) mapper.valueToTree(old);
    json.remove("publicationPrecision");
    assertEquals(
        PublicationPrecision.UNKNOWN,
        mapper.treeToValue(json, SourcePost.class).publicationPrecision());
    json.put("publishedAt", "2026-12-25T00:00:00Z");
    assertEquals(
        PublicationPrecision.SECOND,
        mapper.treeToValue(json, SourcePost.class).publicationPrecision());
    json.put("publicationPrecision", "DAY");
    assertEquals(
        PublicationPrecision.DAY,
        mapper.treeToValue(json, SourcePost.class).publicationPrecision());
  }

  private SourcePost post() {
    return new SourcePost(
        "synthetic-post",
        URI.create("https://example.invalid/post/1"),
        null,
        "",
        ContentState.NO_CAPTION,
        null,
        Instant.parse("2026-12-29T00:00:00Z"),
        List.of());
  }

  @Test
  void unknownDateRemainsNullAndImageOnlyIsRepresentable() {
    SourcePost value = post();
    assertNull(value.publishedAt());
    assertEquals(ContentState.NO_CAPTION, value.contentState());
  }

  @Test
  void allSixReturnedPostsSurviveAFivePostRequestHint() {
    var request =
        new SourceRequest(
            UUID.randomUUID(),
            SourceKind.FACEBOOK_PAGE,
            URI.create("https://example.invalid/page"),
            null,
            5);
    var posts = new ArrayList<SourcePost>();
    for (int i = 0; i < 6; i++) posts.add(post());
    var page = new SourcePage(posts, "next", SourcePage.Boundary.MORE, List.of("SOURCE_WARNING"));
    posts.clear();
    assertEquals(5, request.pageSize());
    assertEquals(6, page.posts().size());
    assertThrows(UnsupportedOperationException.class, () -> page.posts().clear());
  }

  @Test
  void paginationCannotClaimMoreWithoutCursorOrEndWithCursor() {
    assertThrows(
        IllegalArgumentException.class,
        () -> new SourcePage(List.of(), null, SourcePage.Boundary.MORE, List.of()));
    assertThrows(
        IllegalArgumentException.class,
        () -> new SourcePage(List.of(), "next", SourcePage.Boundary.END_REPORTED, List.of()));
  }

  @Test
  void sourceWarningsRemainEvenWithUsefulPosts() {
    var page =
        new SourcePage(
            List.of(post()), null, SourcePage.Boundary.UNKNOWN, List.of("PARTIAL_SOURCE"));
    assertEquals(1, page.posts().size());
    assertEquals(List.of("PARTIAL_SOURCE"), page.warningCodes());
  }

  @Test
  void rejectsCredentialsAndUnsafeSchemesInReferenceUrls() {
    assertThrows(
        IllegalArgumentException.class,
        () -> SourcePost.requireHttps(URI.create("file:///etc/passwd")));
    assertThrows(
        IllegalArgumentException.class,
        () -> SourcePost.requireHttps(URI.create("https://user:password@example.invalid/")));
  }

  @Test
  void unreadableContentDoesNotMasqueradeAsValidReadableCaption() {
    assertThrows(
        IllegalArgumentException.class,
        () ->
            new SourcePost(
                "id",
                URI.create("https://example.invalid/1"),
                null,
                "",
                ContentState.PRESENT,
                null,
                Instant.now(),
                List.of()));
  }
}
