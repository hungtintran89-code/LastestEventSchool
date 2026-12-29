package vn.sgunotice;

import static org.assertj.core.api.Assertions.*;

import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import vn.sgunotice.crawler.model.ContentState;
import vn.sgunotice.service.DrlClassifier;

class DrlClassifierTest {
  static Stream<Arguments> cases() {
    return Stream.of(
        Arguments.of("Tham gia được cộng điểm rèn luyện.", true, "CLASSIFIED"),
        Arguments.of(
            "Quyền lợi cộng điểm rèn luyện; đọc kỹ điều kiện trong link đăng ký.",
            true,
            "CLASSIFIED"),
        Arguments.of("Hoàn thành yêu cầu sẽ được cộng 5 ĐRL.", true, "CLASSIFIED"),
        Arguments.of("THAM GIA DUOC CONG DRL", true, "CLASSIFIED"),
        Arguments.of("Được ghi nhận ĐRL nếu hoàn thành đầy đủ.", true, "CLASSIFIED"),
        Arguments.of("Được cộng điểm rèn luyện.\nKHÔNG ĐIỂM DANH DÙM.", true, "CLASSIFIED"),
        Arguments.of("Không chỉ được cộng ĐRL mà còn có giấy chứng nhận.", true, "CLASSIFIED"),
        Arguments.of("Hoạt động không cộng ĐRL.", false, "CLASSIFIED"),
        Arguments.of("Không được cộng điểm rèn luyện.", false, "CLASSIFIED"),
        Arguments.of("Chưa được công nhận ĐRL.", false, "CLASSIFIED"),
        Arguments.of("Hướng dẫn chấm điểm rèn luyện cuối kỳ.", false, "CLASSIFIED"),
        Arguments.of("Nộp điểm rèn luyện đúng hạn.", false, "CLASSIFIED"),
        Arguments.of("Môi trường rèn luyện kỹ năng cho sinh viên.", false, "CLASSIFIED"),
        Arguments.of("Đăng ký tình nguyện. Có giấy chứng nhận.", false, "CLASSIFIED"),
        Arguments.of("Tham gia có được cộng ĐRL không?", null, "REVIEW"),
        Arguments.of("Dự kiến được cộng ĐRL.", null, "REVIEW"),
        Arguments.of("Ví dụ: sinh viên được cộng ĐRL.", null, "REVIEW"),
        Arguments.of(
            "Hoạt động A được cộng ĐRL.\nHoạt động B không được cộng ĐRL.", null, "REVIEW"),
        Arguments.of("Thông tin ĐRL sẽ được cập nhật sau.", null, "REVIEW"),
        Arguments.of("Hướng dẫn chấm điểm và cách được cộng ĐRL.", null, "REVIEW"));
  }

  @ParameterizedTest
  @MethodSource("cases")
  void classifiesOnlyExplicitSupportedAwards(String content, Boolean flag, String status) {
    var result = DrlClassifier.classify(null, content, ContentState.PRESENT);
    assertThat(result.hasDrl()).isEqualTo(flag);
    assertThat(result.status()).isEqualTo(status);
    if (Boolean.TRUE.equals(flag)) assertThat(content).contains(result.evidence());
  }

  @Test
  void unknownContentIsNotNegativeAndTitleDoesNotHidePositiveCaption() {
    for (var state :
        new ContentState[] {
          ContentState.NO_CAPTION, ContentState.UNAVAILABLE, ContentState.PARTIAL
        }) assertThat(DrlClassifier.classify(null, "được cộng ĐRL", state).hasDrl()).isNull();
    assertThat(
            DrlClassifier.classify(
                    "[ĐRL] Hoạt động sinh viên", "Tham gia được cộng ĐRL.", ContentState.PRESENT)
                .hasDrl())
        .isTrue();
  }
}
