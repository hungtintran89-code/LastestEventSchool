package vn.sgunotice;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.OutputStream;
import java.net.CookieManager;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.sgunotice.service.GeminiDrlAiClient;
import vn.sgunotice.service.RuntimeSettingsService;
import vn.sgunotice.service.SecretBox;
import vn.sgunotice.service.SubscriptionNotificationService;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles({"local", "data"})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class RuntimeSettingsIT {
  private static final String ADMIN_USER = "cfg-it-admin";
  private static final String ADMIN_PASS = "CfgAdminPass_2026_SecretVal";
  private static final String ADMIN_HASH =
      PasswordEncoderFactories.createDelegatingPasswordEncoder().encode(ADMIN_PASS);

  private static final List<String> TG_PATHS = new CopyOnWriteArrayList<>();
  private static HttpServer mockTgServer;
  private static ExecutorService mockPool;

  @BeforeAll
  static void startMockTelegram() throws Exception {
    mockPool = Executors.newFixedThreadPool(2);
    mockTgServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    mockTgServer.setExecutor(mockPool);
    mockTgServer.createContext(
        "/",
        exchange -> {
          exchange.getRequestBody().readAllBytes();
          TG_PATHS.add(exchange.getRequestURI().getPath());
          byte[] bytes =
              "{\"ok\":true,\"result\":{\"message_id\":7777}}".getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().add("Content-Type", "application/json");
          exchange.getResponseHeaders().add("Connection", "close");
          exchange.sendResponseHeaders(200, bytes.length);
          try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
          }
        });
    mockTgServer.start();
  }

  @AfterAll
  static void stopMockTelegram() {
    if (mockTgServer != null) mockTgServer.stop(0);
    if (mockPool != null) mockPool.shutdownNow();
  }

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("app.admin.enabled", () -> "true");
    registry.add("app.admin.username", () -> ADMIN_USER);
    registry.add("app.admin.password-hash", () -> ADMIN_HASH);
    registry.add("server.servlet.session.cookie.secure", () -> "false");
    registry.add("app.feed.cursor-hmac-secret", () -> "test-persistent-master-key-32bytes-ok");
    registry.add("app.telegram.dispatcher-enabled", () -> "false");
    registry.add("app.telegram.bot-token", () -> "");
    registry.add(
        "app.telegram.api-base-url",
        () -> "http://127.0.0.1:" + mockTgServer.getAddress().getPort());
    registry.add("app.telegram.allow-local-test-endpoint", () -> "true");
    registry.add("app.drl-ai.enabled", () -> "false");
    registry.add("app.drl-ai.api-key", () -> "");
  }

  @LocalServerPort int port;
  @Autowired JdbcTemplate jdbc;
  @Autowired RuntimeSettingsService runtimeSettings;
  @Autowired SubscriptionNotificationService subService;
  @Autowired GeminiDrlAiClient aiClient;
  @Autowired JsonMapper mapper;

  @BeforeEach
  @AfterEach
  void reset() {
    TG_PATHS.clear();
    jdbc.execute("TRUNCATE TABLE runtime_integration_settings, admin_audit_events CASCADE");
    runtimeSettings.invalidateCache();
  }

  @Test
  void secretBoxEncryptsWithRandomIvAndRejectsTampering() {
    SecretBox box = new SecretBox("master-key-for-unit-test".getBytes(StandardCharsets.UTF_8));
    SecretBox otherBox = new SecretBox("different-master-key".getBytes(StandardCharsets.UTF_8));
    String secret = "fake-test-secret-value-for-secretbox-0001";

    String ct1 = box.encrypt(secret);
    String ct2 = box.encrypt(secret);

    assertThat(ct1).startsWith("v1:").doesNotContain(secret);
    assertThat(ct1).isNotEqualTo(ct2);
    assertThat(box.decrypt(ct1)).isEqualTo(secret);
    assertThat(box.decrypt(ct2)).isEqualTo(secret);
    assertThat(otherBox.decrypt(ct1)).isNull();
    assertThat(box.decrypt(ct1 + "A")).isNull();
  }

  @Test
  void adminSettingsRequireAuthAndCsrfStoreEncryptedSecretsAndHotReloadWithoutRestart()
      throws Exception {
    HttpClient http = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();

    // 1. Unauthenticated access rejected with 401
    HttpResponse<String> unauth =
        http.send(
            HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/admin/settings"))
                .GET()
                .build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(unauth.statusCode()).isEqualTo(401);

    String csrf = fetchCsrf(http);
    loginAdmin(http, csrf);
    csrf = fetchCsrf(http);

    // 2. Missing CSRF rejected with 403
    String rawTgToken = "998877:fake-live-hot-reload-token-for-it-0001";
    HttpResponse<String> noCsrf =
        http.send(
            HttpRequest.newBuilder(
                    URI.create("http://127.0.0.1:" + port + "/api/admin/settings/telegram"))
                .header("Content-Type", "application/json")
                .PUT(
                    HttpRequest.BodyPublishers.ofString(
                        """
                        {"dispatcherEnabled":true,"botUsername":"sgu_live_bot","botToken":"%s","clearBotToken":false}
                        """
                            .formatted(rawTgToken)))
                .build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(noCsrf.statusCode()).isEqualTo(403);

    // 3. Save Telegram settings with CSRF -> encrypted at rest, never returned in JSON, hot-active
    HttpResponse<String> tgSaved =
        http.send(
            HttpRequest.newBuilder(
                    URI.create("http://127.0.0.1:" + port + "/api/admin/settings/telegram"))
                .header("Content-Type", "application/json")
                .header("X-CSRF-TOKEN", csrf)
                .PUT(
                    HttpRequest.BodyPublishers.ofString(
                        """
                        {"dispatcherEnabled":true,"botUsername":"@sgu_live_bot","botToken":"%s","clearBotToken":false}
                        """
                            .formatted(rawTgToken)))
                .build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(tgSaved.statusCode()).isEqualTo(200);
    assertThat(tgSaved.body()).doesNotContain(rawTgToken);
    JsonNode tgJson = mapper.readTree(tgSaved.body());
    assertThat(tgJson.path("telegramBotTokenSet").asBoolean()).isTrue();
    assertThat(tgJson.path("telegramBotUsername").asString()).isEqualTo("sgu_live_bot");
    assertThat(tgJson.path("dispatcherEnabled").asBoolean()).isTrue();
    assertThat(tgJson.path("persistentEncryptionKeyConfigured").asBoolean()).isTrue();

    String dbTokenVal =
        jdbc.queryForObject(
            "SELECT value_text FROM runtime_integration_settings WHERE setting_key = 'telegram.bot_token'",
            String.class);
    assertThat(dbTokenVal).startsWith("v1:").doesNotContain(rawTgToken);

    assertThat(subService.publicConfig().telegramEnabled()).isTrue();
    assertThat(subService.publicConfig().telegramBotUsername()).isEqualTo("sgu_live_bot");

    // 4. Admin test-telegram endpoint uses newly hot-loaded token immediately
    HttpResponse<String> tgTest =
        http.send(
            HttpRequest.newBuilder(
                    URI.create(
                        "http://127.0.0.1:" + port + "/api/admin/notifications/test-telegram"))
                .header("Content-Type", "application/json")
                .header("X-CSRF-TOKEN", csrf)
                .POST(HttpRequest.BodyPublishers.ofString("{\"chatId\":\"777888999\"}"))
                .build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(tgTest.statusCode()).isEqualTo(200);
    assertThat(mapper.readTree(tgTest.body()).path("delivered").asBoolean()).isTrue();
    assertThat(TG_PATHS).contains("/bot" + rawTgToken + "/sendMessage");

    // 5. Save AI settings -> then change model with blank API key -> key stays intact!
    String rawAiKey = "fake-live-hot-swap-gemini-key-for-it-0001";
    HttpResponse<String> aiSaved =
        http.send(
            HttpRequest.newBuilder(
                    URI.create("http://127.0.0.1:" + port + "/api/admin/settings/ai"))
                .header("Content-Type", "application/json")
                .header("X-CSRF-TOKEN", csrf)
                .PUT(
                    HttpRequest.BodyPublishers.ofString(
                        """
                        {"enabled":true,"model":"gemini-4-helium","apiKey":"%s","clearApiKey":false,"minConfidence":0.8,"dailyBudget":40}
                        """
                            .formatted(rawAiKey)))
                .build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(aiSaved.statusCode()).isEqualTo(200);
    assertThat(aiSaved.body()).doesNotContain(rawAiKey);
    assertThat(aiClient.isConfigured()).isTrue();
    assertThat(aiClient.effectiveRuleVersion()).endsWith("+ai:gemini-4-helium");

    String dbAiVal =
        jdbc.queryForObject(
            "SELECT value_text FROM runtime_integration_settings WHERE setting_key = 'ai.api_key'",
            String.class);
    assertThat(dbAiVal).startsWith("v1:").doesNotContain(rawAiKey);

    HttpResponse<String> aiModelSwapped =
        http.send(
            HttpRequest.newBuilder(
                    URI.create("http://127.0.0.1:" + port + "/api/admin/settings/ai"))
                .header("Content-Type", "application/json")
                .header("X-CSRF-TOKEN", csrf)
                .PUT(
                    HttpRequest.BodyPublishers.ofString(
                        """
                        {"enabled":true,"model":"gemini-2.5-flash","apiKey":"","clearApiKey":false,"minConfidence":0.75,"dailyBudget":25}
                        """))
                .build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(aiModelSwapped.statusCode()).isEqualTo(200);
    assertThat(mapper.readTree(aiModelSwapped.body()).path("aiApiKeySet").asBoolean()).isTrue();
    assertThat(aiClient.isConfigured()).isTrue();
    assertThat(aiClient.effectiveRuleVersion()).endsWith("+ai:gemini-2.5-flash");

    // 6. Save Mail SMTP settings -> encrypted password, reflected in publicConfig immediately
    String rawSmtpPass = "abcd efgh ijkl mnop";
    HttpResponse<String> mailSaved =
        http.send(
            HttpRequest.newBuilder(
                    URI.create("http://127.0.0.1:" + port + "/api/admin/settings/mail"))
                .header("Content-Type", "application/json")
                .header("X-CSRF-TOKEN", csrf)
                .PUT(
                    HttpRequest.BodyPublishers.ofString(
                        """
                        {"enabled":true,"host":"smtp.gmail.com","port":587,"username":"sender@gmail.com","password":"%s","clearPassword":false,"fromAddress":"sender@gmail.com","fromName":"Bảng tin sự kiện","startTls":true,"ssl":false,"publicBaseUrl":"http://127.0.0.1:5173"}
                        """
                            .formatted(rawSmtpPass)))
                .build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(mailSaved.statusCode()).isEqualTo(200);
    assertThat(mailSaved.body()).doesNotContain(rawSmtpPass);
    assertThat(mapper.readTree(mailSaved.body()).path("mailPasswordSet").asBoolean()).isTrue();
    assertThat(subService.publicConfig().emailEnabled()).isTrue();

    String dbMailPass =
        jdbc.queryForObject(
            "SELECT value_text FROM runtime_integration_settings WHERE setting_key = 'mail.password'",
            String.class);
    assertThat(dbMailPass).startsWith("v1:").doesNotContain(rawSmtpPass);
  }

  private String fetchCsrf(HttpClient http) throws Exception {
    HttpResponse<String> resp =
        http.send(
            HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/admin/auth/csrf"))
                .GET()
                .build(),
            HttpResponse.BodyHandlers.ofString());
    return mapper.readTree(resp.body()).path("token").asString();
  }

  private void loginAdmin(HttpClient http, String csrf) throws Exception {
    String form =
        "username="
            + URLEncoder.encode(ADMIN_USER, StandardCharsets.UTF_8)
            + "&password="
            + URLEncoder.encode(ADMIN_PASS, StandardCharsets.UTF_8);
    HttpResponse<String> resp =
        http.send(
            HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/admin/auth/login"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("X-CSRF-TOKEN", csrf)
                .POST(HttpRequest.BodyPublishers.ofString(form))
                .build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(resp.statusCode()).isEqualTo(200);
  }
}
