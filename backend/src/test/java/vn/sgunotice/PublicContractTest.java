package vn.sgunotice;

import static org.assertj.core.api.Assertions.*;

import java.io.InputStream;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.json.JsonMapper;
import vn.sgunotice.crawler.model.SourceKind;
import vn.sgunotice.crawler.spi.SourcePage;
import vn.sgunotice.dto.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("foundation")
class PublicContractTest {
  @Test
  void facultyCatalogFixtureHasOnlyPublicFieldsAndRoundTrips() throws Exception {
    var rows = fixture("faculties.json", FacultyView[].class);
    assertThat(rows).hasSize(2);
    assertThat(mapper.readValue(mapper.writeValueAsString(rows), FacultyView[].class))
        .containsExactly(rows);
  }

  @Autowired JsonMapper mapper;

  private <T> T fixture(String name, Class<T> type) throws Exception {
    try (InputStream stream = getClass().getResourceAsStream("/contracts/" + name)) {
      assertThat(stream).as("fixture %s", name).isNotNull();
      return mapper.readValue(stream, type);
    }
  }

  @Test
  void feedFixtureRoundTripsAndDateFallbackIsExplicit() throws Exception {
    var page = fixture("feed-page.json", FeedPage.class);
    var first = page.items().getFirst();
    assertThat(first.sourceKind()).isEqualTo(SourceKind.FACEBOOK_PAGE);
    assertThat(first.publishedAt()).isNull();
    assertThat(first.dateBasis()).isEqualTo(AnnouncementView.DateBasis.FIRST_SEEN);
    assertThat(first.displayTime()).isEqualTo(first.firstSeenAt());
    assertThat(page.items().get(1).dateBasis()).isEqualTo(AnnouncementView.DateBasis.PUBLISHED);
    String json = mapper.writeValueAsString(page);
    assertThat(mapper.readValue(json, FeedPage.class)).isEqualTo(page);
    Map<?, ?> raw = mapper.readValue(json, Map.class);
    Map<?, ?> item = (Map<?, ?>) ((List<?>) raw.get("items")).getFirst();
    assertThat(item.get("sourceKind")).isEqualTo("FACEBOOK_PAGE");
    assertThat(item.get("displayTime")).isEqualTo("2026-12-29T00:00:00Z");
    assertThat(item.containsKey("publishedAt")).isTrue();
    assertThat(item.containsKey("contentText")).isFalse();
    assertThat(item.containsKey("raw")).isFalse();
  }

  @Test
  void missingDateCannotPretendToBePublishedDate() throws Exception {
    var p = fixture("feed-page.json", FeedPage.class).items().getFirst();
    assertThatThrownBy(() ->
            new AnnouncementView(
                p.id(),
                p.sourceId(),
                p.sourceName(),
                p.sourceKind(),
                p.label(),
                p.excerpt(),
                p.originalUrl(),
                null,
                p.firstSeenAt(),
                p.displayTime(),
                AnnouncementView.DateBasis.PUBLISHED,
                p.contentState()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() ->
            new AnnouncementView(
                p.id(),
                p.sourceId(),
                p.sourceName(),
                p.sourceKind(),
                p.label(),
                p.excerpt(),
                p.originalUrl(),
                null,
                p.firstSeenAt(),
                Instant.EPOCH,
                p.dateBasis(),
                p.contentState()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void excerptLimitCountsUnicodeCodePoints() throws Exception {
    var p = fixture("feed-page.json", FeedPage.class).items().getFirst();
    var valid =
        new AnnouncementView(
            p.id(),
            p.sourceId(),
            p.sourceName(),
            p.sourceKind(),
            p.label(),
            "😀".repeat(280),
            p.originalUrl(),
            null,
            p.firstSeenAt(),
            p.displayTime(),
            p.dateBasis(),
            p.contentState());
    assertThat(valid.excerpt().codePointCount(0, valid.excerpt().length())).isEqualTo(280);
    assertThatThrownBy(() ->
            new AnnouncementView(
                p.id(),
                p.sourceId(),
                p.sourceName(),
                p.sourceKind(),
                p.label(),
                "x".repeat(281),
                p.originalUrl(),
                null,
                p.firstSeenAt(),
                p.displayTime(),
                p.dateBasis(),
                p.contentState()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void sourceFixturePreservesImageOnlyStatusAndWarning() throws Exception {
    var page = fixture("source-page.json", SourcePage.class);
    assertThat(page.posts().getFirst().publishedAt()).isNull();
    assertThat(page.posts().getFirst().content()).isEmpty();
    assertThat(page.posts().getFirst().media()).hasSize(1);
    assertThat(page.warningCodes()).containsExactly("SOURCE_WARNING");
  }

  @Test
  void publicConfigIsDisabledWithoutInventedTelegramChannel() throws Exception {
    var config = fixture("public-config.json", PublicConfig.class);
    assertThat(config.telegramEnabled()).isFalse();
    assertThat(config.telegramChannelUrl()).isNull();
    assertThat(mapper.writeValueAsString(config)).doesNotContain("password", "token");
    assertThatThrownBy(() -> new PublicConfig("sgu-cntt", "CNTT", true, null))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void problemFixtureRoundTripsSafely() throws Exception {
    var problem = fixture("problem.json", ProblemView.class);
    assertThat(problem.status()).isEqualTo(400);
    assertThat(problem.code()).isEqualTo("INVALID_CURSOR");
    String json = mapper.writeValueAsString(problem);
    assertThat(mapper.readValue(json, ProblemView.class)).isEqualTo(problem);
  }
}
