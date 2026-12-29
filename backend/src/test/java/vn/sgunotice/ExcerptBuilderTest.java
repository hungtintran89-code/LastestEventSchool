package vn.sgunotice;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import vn.sgunotice.crawler.model.ContentState;
import vn.sgunotice.service.ExcerptBuilder;

class ExcerptBuilderTest {
  @org.junit.jupiter.api.Test
  void malformedMarkupIsHandledWithinABoundedTime() {
    org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(
        java.time.Duration.ofSeconds(2),
        () -> {
          String excerpt =
              vn.sgunotice.service.ExcerptBuilder.buildExcerpt(
                  "<".repeat(200_000), vn.sgunotice.crawler.model.ContentState.PRESENT);
          org.assertj.core.api.Assertions.assertThat(excerpt.codePointCount(0, excerpt.length()))
              .isLessThanOrEqualTo(280);
        });
  }

  @Test
  void truncatesUnicodeEmojiAndVietnameseByCodePoints() {
    String emojiText = "😀".repeat(300);
    String excerpt = ExcerptBuilder.buildExcerpt(emojiText, ContentState.PRESENT);
    assertThat(excerpt.codePointCount(0, excerpt.length())).isEqualTo(280);
    assertThat(excerpt).endsWith("\u2026");

    String longTitle = "Thông báo lịch thi học kỳ ".repeat(12);
    String label = ExcerptBuilder.buildLabel(longTitle, "body", ContentState.PRESENT);
    assertThat(label.codePointCount(0, label.length())).isLessThanOrEqualTo(160);
    assertThat(label).endsWith("\u2026");
  }

  @Test
  void stripsRawHtmlAndControlCharsAndExtractsFirstLineLabel() {
    String caption =
        "\n  <b>#ThôngBáoSGU</b>\u0007  \nDòng thứ hai có <script>alert(1)</script> nội dung";
    String label = ExcerptBuilder.buildLabel(null, caption, ContentState.PRESENT);
    String excerpt = ExcerptBuilder.buildExcerpt(caption, ContentState.PRESENT);

    assertThat(label).isEqualTo("#ThôngBáoSGU");
    assertThat(label).doesNotContain("<b>", "<script>");
    assertThat(excerpt).doesNotContain("<b>", "<script>", "\u0007");
    assertThat(excerpt).contains("#ThôngBáoSGU", "Dòng thứ hai");
  }

  @Test
  void imageOnlyAndUnavailableUseNeutralLabelAndEmptyExcerpt() {
    assertThat(ExcerptBuilder.buildLabel(null, "", ContentState.NO_CAPTION)).isNotBlank();
    assertThat(ExcerptBuilder.buildExcerpt("", ContentState.NO_CAPTION)).isEmpty();
    assertThat(ExcerptBuilder.buildLabel(null, "", ContentState.UNAVAILABLE)).isNotBlank();
    assertThat(ExcerptBuilder.buildExcerpt("", ContentState.UNAVAILABLE)).isEmpty();
  }
}
