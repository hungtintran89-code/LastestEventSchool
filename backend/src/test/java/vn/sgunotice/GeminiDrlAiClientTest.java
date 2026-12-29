package vn.sgunotice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import vn.sgunotice.config.DrlAiProperties;
import vn.sgunotice.crawler.model.ContentState;
import vn.sgunotice.service.DrlClassifier;
import vn.sgunotice.service.GeminiDrlAiClient;

class GeminiDrlAiClientTest {
  private static final String FAKE_KEY = "fake-test-gemini-key-for-drl-unit-tests-0001";

  @Test
  void tier1UpgradedRulesDetectNaturalSguPhrasingAndFlagGrayZoneForAi() {
    var plusPoints =
        DrlClassifier.classify(
            "Hội thảo AI", "Tham gia đầy đủ nhận +5 ĐRL học kỳ 2.", ContentState.PRESENT);
    assertThat(plusPoints.hasDrl()).isTrue();
    assertThat(plusPoints.aiCandidate()).isFalse();

    var grayActivity =
        DrlClassifier.classify(
            "Tọa đàm kỹ năng",
            "Đăng ký tọa đàm sinh viên. Quyền lợi: giấy chứng nhận tham gia mục 2.",
            ContentState.PRESENT);
    assertThat(grayActivity.hasDrl()).isFalse();
    assertThat(grayActivity.aiCandidate()).isTrue();

    var plainSchedule =
        DrlClassifier.classify(
            "Lịch thi", "Sinh viên xem phòng thi học kỳ 2 tại cổng đào tạo.", ContentState.PRESENT);
    assertThat(plainSchedule.hasDrl()).isFalse();
    assertThat(plainSchedule.aiCandidate()).isFalse();
  }

  @Test
  void tier2AndTier3VerifyConfidenceBudgetHeaderKeyAndFailOpen() throws Exception {
    AtomicReference<String> responseText = new AtomicReference<>();
    AtomicReference<String> seenHeaderKey = new AtomicReference<>();
    AtomicReference<String> seenQuery = new AtomicReference<>();
    AtomicInteger statusCode = new AtomicInteger(200);

    HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    var pool = Executors.newFixedThreadPool(2);
    server.setExecutor(pool);
    server.createContext(
        "/",
        exchange -> {
          exchange.getRequestBody().readAllBytes();
          seenHeaderKey.set(exchange.getRequestHeaders().getFirst("x-goog-api-key"));
          seenQuery.set(exchange.getRequestURI().getRawQuery());
          int st = statusCode.get();
          byte[] bytes = responseText.get().getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().add("Content-Type", "application/json");
          exchange.getResponseHeaders().add("Connection", "close");
          exchange.sendResponseHeaders(st, bytes.length);
          try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
          }
        });
    server.start();
    try {
      DrlAiProperties props =
          new DrlAiProperties(
              true,
              FAKE_KEY,
              "gemini-2.5-flash-lite",
              "http://127.0.0.1:" + server.getAddress().getPort(),
              true,
              0.75,
              3,
              Duration.ofSeconds(2),
              Duration.ofSeconds(2));
      assertThat(props.toString()).doesNotContain(FAKE_KEY);

      GeminiDrlAiClient client =
          new GeminiDrlAiClient(
              props,
              JsonMapper.builder().build(),
              Clock.fixed(Instant.parse("2026-12-29T12:00:00Z"), ZoneOffset.UTC));

      // 1. High-confidence true -> AI_CONFIRMED_AWARD; API key sent ONLY in header, never query.
      responseText.set(
          "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"{\\\"hasDrl\\\":true,\\\"confidence\\\":0.92,\\\"evidence\\\":\\\"Quyền lợi giấy chứng nhận tính mục 2 ĐRL\\\"}\"}]}}]}");
      var confirmed = client.classifyGrayZone("Hội thảo", "Quyền lợi giấy chứng nhận tính mục 2.");
      assertThat(confirmed).isPresent();
      assertThat(confirmed.get().hasDrl()).isTrue();
      assertThat(confirmed.get().reason()).isEqualTo("AI_CONFIRMED_AWARD");
      assertThat(confirmed.get().evidence()).contains("[AI 92%]");
      assertThat(seenHeaderKey.get()).isEqualTo(FAKE_KEY);
      assertThat(seenQuery.get()).isNull();

      // 2. Low-confidence true (0.60 < 0.75) -> downgraded safely to false (AI_LOW_CONFIDENCE).
      responseText.set(
          "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"{\\\"hasDrl\\\":true,\\\"confidence\\\":0.60,\\\"evidence\\\":\\\"Mơ hồ\\\"}\"}]}}]}");
      var lowConf = client.classifyGrayZone("Hoạt động", "Có thể có quyền lợi.");
      assertThat(lowConf).isPresent();
      assertThat(lowConf.get().hasDrl()).isFalse();
      assertThat(lowConf.get().reason()).isEqualTo("AI_LOW_CONFIDENCE");

      // 3. HTTP 429 rate-limit -> fail-open (Optional.empty) without throwing.
      statusCode.set(429);
      responseText.set("{\"error\":\"quota\"}");
      assertThat(client.classifyGrayZone("Tin", "Nội dung")).isEmpty();

      // 4. Daily budget (3) exhausted -> fail-open without hitting network.
      statusCode.set(200);
      assertThat(client.classifyGrayZone("Tin", "Nội dung 4")).isEmpty();
    } finally {
      server.stop(0);
      pool.shutdownNow();
    }
  }

  @Test
  void enforcesStrictGoogleAiHostAllowlist() {
    DrlAiProperties evilProps =
        new DrlAiProperties(
            true,
            FAKE_KEY,
            "gemini-2.5-flash-lite",
            "https://evil.example",
            false,
            0.75,
            10,
            Duration.ofSeconds(2),
            Duration.ofSeconds(2));
    GeminiDrlAiClient client =
        new GeminiDrlAiClient(evilProps, JsonMapper.builder().build(), Clock.systemUTC());
    assertThatThrownBy(() -> client.classifyGrayZone("Title", "Body"))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("Disallowed DRL AI endpoint host");
  }
}
