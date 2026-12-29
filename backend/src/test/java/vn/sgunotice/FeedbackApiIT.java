package vn.sgunotice;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.sgunotice.service.FeedbackService;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("data")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class FeedbackApiIT {
  static final String PASSWORD = "Feedback-test-only-password-2026!";
  static final String HASH =
      PasswordEncoderFactories.createDelegatingPasswordEncoder().encode(PASSWORD);

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry r) {
    r.add("app.admin.enabled", () -> "true");
    r.add("app.admin.username", () -> "feedback-admin");
    r.add("app.admin.password-hash", () -> HASH);
    r.add("server.servlet.session.cookie.secure", () -> "false");
  }

  @Autowired Environment env;
  @Autowired JsonMapper json;
  @Autowired JdbcTemplate jdbc;
  @Autowired FeedbackService feedbackService;

  HttpClient client;
  CookieManager cookies;

  @BeforeEach
  void setup() {
    jdbc.execute("TRUNCATE user_feedback, admin_audit_events");
    feedbackService.resetRateLimitForTests();
    cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
    client =
        HttpClient.newBuilder()
            .cookieHandler(cookies)
            .connectTimeout(Duration.ofSeconds(5))
            .build();
  }

  @AfterEach
  void close() {
    client.close();
  }

  private HttpResponse<String> req(
      String method, String path, String contentType, String csrf, String body) throws Exception {
    var builder =
        HttpRequest.newBuilder(
                URI.create(
                    "http://127.0.0.1:" + env.getRequiredProperty("local.server.port") + path))
            .timeout(Duration.ofSeconds(10));
    if (contentType != null) builder.header("Content-Type", contentType);
    if (csrf != null) builder.header("X-CSRF-TOKEN", csrf);
    builder.method(
        method,
        body == null
            ? HttpRequest.BodyPublishers.noBody()
            : HttpRequest.BodyPublishers.ofString(body));
    return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
  }

  private String csrf() throws Exception {
    var r = req("GET", "/api/admin/auth/csrf", null, null, null);
    assertThat(r.statusCode()).isEqualTo(200);
    return json.readTree(r.body()).path("token").asString();
  }

  private void loginAdmin() throws Exception {
    var r =
        req(
            "POST",
            "/api/admin/auth/login",
            "application/x-www-form-urlencoded",
            csrf(),
            "username=feedback-admin&password="
                + URLEncoder.encode(PASSWORD, StandardCharsets.UTF_8));
    assertThat(r.statusCode()).isEqualTo(200);
  }

  @Test
  void publicFeedbackSubmitsValidatesHoneypotAndRateLimits() throws Exception {
    // Public GET/DELETE must be 405 (read-list belongs only to /api/admin/feedback)
    assertThat(req("GET", "/api/v1/feedback", null, null, null).statusCode()).isEqualTo(405);
    assertThat(req("DELETE", "/api/v1/feedback", null, null, null).statusCode()).isEqualTo(405);

    // Honeypot filled -> 400 and no DB insert
    var bot =
        req(
            "POST",
            "/api/v1/feedback",
            "application/json",
            null,
            "{\"category\":\"FEATURE_REQUEST\",\"message\":\"Bot spam payload\",\"website\":\"https://spam.invalid\"}");
    assertThat(bot.statusCode()).isEqualTo(400);
    assertThat(jdbc.queryForObject("SELECT count(*) FROM user_feedback", Integer.class)).isZero();

    // Too short / bad category -> 400
    assertThat(
            req(
                    "POST",
                    "/api/v1/feedback",
                    "application/json",
                    null,
                    "{\"category\":\"UNKNOWN\",\"message\":\"Valid message length\"}")
                .statusCode())
        .isEqualTo(400);
    assertThat(
            req(
                    "POST",
                    "/api/v1/feedback",
                    "application/json",
                    null,
                    "{\"category\":\"BUG_REPORT\",\"message\":\"hi\"}")
                .statusCode())
        .isEqualTo(400);

    // 3 valid submissions succeed (201), 4th hits 429 rate limit
    for (int i = 1; i <= 3; i++) {
      var ok =
          req(
              "POST",
              "/api/v1/feedback",
              "application/json",
              null,
              "{\"category\":\"FEATURE_REQUEST\",\"message\":\"Đề xuất cải tiến số "
                  + i
                  + "\",\"contact\":\"sv-cntt@example.invalid\"}");
      assertThat(ok.statusCode()).isEqualTo(201);
      JsonNode node = json.readTree(ok.body());
      assertThat(node.path("status").asString()).isEqualTo("NEW");
      assertThat(node.path("category").asString()).isEqualTo("FEATURE_REQUEST");
      assertThat(node.has("message")).isFalse();
    }

    var limited =
        req(
            "POST",
            "/api/v1/feedback",
            "application/json",
            null,
            "{\"category\":\"OTHER\",\"message\":\"Góp ý thứ tư vượt giới hạn\"}");
    assertThat(limited.statusCode()).isEqualTo(429);
    assertThat(limited.body()).contains("FEEDBACK_RATE_LIMITED");
    assertThat(limited.headers().firstValue("Retry-After")).contains("900");
    assertThat(jdbc.queryForObject("SELECT count(*) FROM user_feedback", Integer.class))
        .isEqualTo(3);
  }

  @Test
  void adminCanListUpdateStatusAndDeleteFeedbackWithAuthAndCsrf() throws Exception {
    var created =
        req(
            "POST",
            "/api/v1/feedback",
            "application/json",
            null,
            "{\"category\":\"NEW_SOURCE\",\"message\":\"Xin thêm Page Khoa Toán - Ứng dụng\",\"contact\":\"Sinh viên K24\"}");
    assertThat(created.statusCode()).isEqualTo(201);
    String id = json.readTree(created.body()).path("id").asString();

    // Anonymous cannot view or mutate admin feedback
    assertThat(req("GET", "/api/admin/feedback", null, null, null).statusCode()).isEqualTo(401);
    assertThat(
            req(
                    "PUT",
                    "/api/admin/feedback/" + id + "/status",
                    "application/json",
                    null,
                    "{\"status\":\"READ\"}")
                .statusCode())
        .isEqualTo(403);

    loginAdmin();
    var list = req("GET", "/api/admin/feedback?status=NEW", null, null, null);
    assertThat(list.statusCode()).isEqualTo(200);
    JsonNode items = json.readTree(list.body());
    assertThat(items.size()).isEqualTo(1);
    assertThat(items.get(0).path("id").asString()).isEqualTo(id);
    assertThat(items.get(0).path("message").asString()).contains("Khoa Toán");

    // Missing CSRF -> 403
    assertThat(
            req(
                    "PUT",
                    "/api/admin/feedback/" + id + "/status",
                    "application/json",
                    null,
                    "{\"status\":\"READ\"}")
                .statusCode())
        .isEqualTo(403);

    var updated =
        req(
            "PUT",
            "/api/admin/feedback/" + id + "/status",
            "application/json",
            csrf(),
            "{\"status\":\"READ\"}");
    assertThat(updated.statusCode()).isEqualTo(200);
    assertThat(json.readTree(updated.body()).path("status").asString()).isEqualTo("READ");

    assertThat(req("GET", "/api/admin/feedback?status=NEW", null, null, null).body())
        .isEqualTo("[]");
    assertThat(req("DELETE", "/api/admin/feedback/" + id, null, csrf(), null).statusCode())
        .isEqualTo(204);
    assertThat(jdbc.queryForObject("SELECT count(*) FROM user_feedback", Integer.class)).isZero();
    assertThat(jdbc.queryForObject("SELECT count(*) FROM admin_audit_events", Integer.class))
        .isEqualTo(2);
  }
}
