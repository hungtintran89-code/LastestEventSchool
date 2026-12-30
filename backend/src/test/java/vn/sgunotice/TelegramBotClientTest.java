package vn.sgunotice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import vn.sgunotice.config.TelegramProperties;
import vn.sgunotice.dto.TelegramOutboxCandidate;
import vn.sgunotice.service.TelegramBotClient;
import vn.sgunotice.service.TelegramMessageFormatter;

class TelegramBotClientTest {
  private static final String FAKE_TOKEN = "123456:fake-secret-token-for-unit-tests-0001";

  @Test
  void formatsAnnouncementWithDrlBadgeAndDayPrecisionWithoutMidnight() {
    TelegramOutboxCandidate dayItem =
        new TelegramOutboxCandidate(
            UUID.randomUUID(),
            UUID.randomUUID(),
            "sgu-public-channel",
            1,
            "Phòng CTSV SGU",
            "Hội thảo <b>kỹ năng</b> cộng ĐRL",
            "Tham gia được cộng 5 điểm rèn luyện học kỳ này.",
            "PRESENT",
            "https://ctsv.sgu.edu.vn/hoi-thao",
            Instant.parse("2026-04-15T00:00:00Z"),
            Instant.parse("2026-04-15T01:00:00Z"),
            "DAY",
            Boolean.TRUE);

    String formatted = TelegramMessageFormatter.formatAnnouncement(dayItem);
    assertThat(formatted)
        .contains("Phòng CTSV SGU [+ĐRL]")
        .contains("Hội thảo kỹ năng cộng ĐRL")
        .contains("15/04/2026 (chỉ có ngày đăng)")
        .doesNotContain("00:00")
        .doesNotContain("<b>")
        .contains("https://ctsv.sgu.edu.vn/hoi-thao");
  }

  @Test
  void enforcesStrictHostAllowlistAndNeverPrintsTokenInPropertiesOrRedaction() {
    TelegramProperties prodProps =
        new TelegramProperties(
            false,
            "sgu-public-channel",
            FAKE_TOKEN,
            "@sgu_test_channel",
            "https://evil.example",
            false,
            10,
            5,
            Duration.ofMinutes(2),
            Duration.ofSeconds(2),
            Duration.ofSeconds(2),
            null);
    assertThat(prodProps.toString()).doesNotContain(FAKE_TOKEN).doesNotContain("@sgu_test_channel");

    TelegramBotClient client = new TelegramBotClient(prodProps, JsonMapper.builder().build());
    assertThatThrownBy(() -> client.sendMessage("hello"))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("Disallowed Telegram API endpoint host");

    String rawLog = "POST https://api.telegram.org/bot" + FAKE_TOKEN + "/sendMessage failed";
    assertThat(TelegramBotClient.redactToken(rawLog, FAKE_TOKEN))
        .doesNotContain(FAKE_TOKEN)
        .contains("[REDACTED]");
  }

  @Test
  void handles200Sent429RetryAfter500Retry401DeadAndTimeoutUncertain() throws Exception {
    AtomicInteger mode = new AtomicInteger(200);
    AtomicReference<String> lastPath = new AtomicReference<>();
    HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/",
        exchange -> {
          exchange.getRequestBody().readAllBytes();
          lastPath.set(exchange.getRequestURI().getPath());
          int current = mode.get();
          if (current == 999) {
            try {
              Thread.sleep(1500);
            } catch (InterruptedException ignored) {
              Thread.currentThread().interrupt();
            }
          }
          String body;
          int status;
          switch (current) {
            case 200 -> {
              status = 200;
              body = "{\"ok\":true,\"result\":{\"message_id\":7788}}";
            }
            case 429 -> {
              status = 429;
              body = "{\"ok\":false,\"parameters\":{\"retry_after\":45}}";
            }
            case 502 -> {
              status = 502;
              body = "bad gateway";
            }
            case 401 -> {
              status = 401;
              body = "{\"ok\":false,\"description\":\"Unauthorized\"}";
            }
            default -> {
              status = 200;
              body = "{\"ok\":true,\"result\":{\"message_id\":9999}}";
            }
          }
          byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().add("Content-Type", "application/json");
          exchange.getResponseHeaders().add("Connection", "close");
          exchange.sendResponseHeaders(status, bytes.length);
          try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
          }
        });
    server.start();
    try {
      int port = server.getAddress().getPort();
      TelegramProperties props =
          new TelegramProperties(
              false,
              "sgu-public-channel",
              FAKE_TOKEN,
              "@sgu_test_channel",
              URI.create("http://127.0.0.1:" + port).toString(),
              true,
              10,
              5,
              Duration.ofMinutes(2),
              Duration.ofSeconds(2),
              Duration.ofMillis(400),
              null);
      TelegramBotClient client = new TelegramBotClient(props, JsonMapper.builder().build());

      mode.set(200);
      var ok = client.sendMessage("Test 200");
      assertThat(ok.outcome()).isEqualTo(TelegramBotClient.Outcome.SENT);
      assertThat(ok.messageId()).isEqualTo("7788");
      assertThat(lastPath.get()).isEqualTo("/bot" + FAKE_TOKEN + "/sendMessage");

      mode.set(429);
      var rl = client.sendMessage("Test 429");
      assertThat(rl.outcome()).isEqualTo(TelegramBotClient.Outcome.RATE_LIMITED);
      assertThat(rl.retryAfterSeconds()).isEqualTo(45);
      assertThat(rl.errorCode()).isEqualTo("TELEGRAM_RATE_LIMITED");

      mode.set(502);
      var srv = client.sendMessage("Test 502");
      assertThat(srv.outcome()).isEqualTo(TelegramBotClient.Outcome.RETRYABLE);
      assertThat(srv.errorCode()).isEqualTo("TELEGRAM_SERVER_ERROR");

      mode.set(401);
      var unauth = client.sendMessage("Test 401");
      assertThat(unauth.outcome()).isEqualTo(TelegramBotClient.Outcome.PERMANENT);
      assertThat(unauth.errorCode()).isEqualTo("TELEGRAM_UNAUTHORIZED");
      assertThat(unauth.toString()).doesNotContain(FAKE_TOKEN);

      mode.set(999);
      var timeout = client.sendMessage("Test timeout");
      assertThat(timeout.outcome()).isEqualTo(TelegramBotClient.Outcome.UNCERTAIN);
      assertThat(timeout.errorCode()).isEqualTo("TELEGRAM_TIMEOUT_UNCERTAIN");
      assertThat(timeout.toString()).doesNotContain(FAKE_TOKEN);
    } finally {
      server.stop(0);
    }
  }
}
