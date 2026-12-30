package vn.sgunotice;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.net.CookieManager;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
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
import vn.sgunotice.config.SyncProperties;
import vn.sgunotice.crawler.model.*;
import vn.sgunotice.crawler.spi.SourcePage;
import vn.sgunotice.dto.*;
import vn.sgunotice.repository.*;
import vn.sgunotice.service.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles({"local", "data"})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class SubscriptionNotificationIT {
  private static final String ADMIN_USER = "sub-it-admin";
  private static final String ADMIN_PASS = "SubAdminPass_2026_SecretVal";
  private static final String ADMIN_HASH =
      PasswordEncoderFactories.createDelegatingPasswordEncoder().encode(ADMIN_PASS);
  private static final String MOCK_BOT_TOKEN = "112233:fake-telegram-bot-token-for-sub-it-0001";

  private static final AtomicInteger TG_MODE = new AtomicInteger(200);
  private static final List<String> TG_SENT_BODIES = new CopyOnWriteArrayList<>();
  private static final List<String> SMTP_SENT_DECODED = new CopyOnWriteArrayList<>();

  private static HttpServer mockTgServer;
  private static ExecutorService mockPool;
  private static ServerSocket mockSmtpServer;

  @BeforeAll
  static void startMocks() throws Exception {
    mockPool = Executors.newFixedThreadPool(4);
    mockTgServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    mockTgServer.setExecutor(mockPool);
    mockTgServer.createContext(
        "/",
        exchange -> {
          String reqBody =
              new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
          TG_SENT_BODIES.add(reqBody);
          int mode = TG_MODE.get();
          int status = mode == 200 ? 200 : mode;
          String resp =
              status == 200
                  ? "{\"ok\":true,\"result\":{\"message_id\":9001}}"
                  : "{\"ok\":false,\"description\":\"Forbidden: bot was blocked by the user\"}";
          byte[] bytes = resp.getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().add("Content-Type", "application/json");
          exchange.getResponseHeaders().add("Connection", "close");
          exchange.sendResponseHeaders(status, bytes.length);
          try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
          }
        });
    mockTgServer.start();

    mockSmtpServer = new ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"));
    mockPool.submit(() -> {
      while (!mockSmtpServer.isClosed()) {
        try (Socket sock = mockSmtpServer.accept()) {
          BufferedReader in =
              new BufferedReader(
                  new InputStreamReader(sock.getInputStream(), StandardCharsets.US_ASCII));
          BufferedWriter out =
              new BufferedWriter(
                  new OutputStreamWriter(sock.getOutputStream(), StandardCharsets.US_ASCII));
          out.write("220 mock-smtp ready\r\n");
          out.flush();
          String line;
          while ((line = in.readLine()) != null) {
            if (line.startsWith("EHLO")) {
              out.write("250-mock-smtp\r\n250 AUTH PLAIN\r\n");
              out.flush();
            } else if (line.startsWith("AUTH ")) {
              out.write("235 OK\r\n");
              out.flush();
            } else if (line.startsWith("MAIL FROM:") || line.startsWith("RCPT TO:")) {
              out.write("250 OK\r\n");
              out.flush();
            } else if (line.equals("DATA")) {
              out.write("354 Go ahead\r\n");
              out.flush();
              StringBuilder raw = new StringBuilder();
              String dl;
              while ((dl = in.readLine()) != null && !dl.equals(".")) {
                raw.append(dl).append("\n");
              }
              String[] parts = raw.toString().split("\n\n", 2);
              String decoded =
                  parts.length == 2
                      ? new String(
                          Base64.getMimeDecoder().decode(parts[1].trim()), StandardCharsets.UTF_8)
                      : raw.toString();
              SMTP_SENT_DECODED.add(raw.toString().split("\n\n", 2)[0] + "\n\n" + decoded);
              out.write("250 OK\r\n");
              out.flush();
            } else if (line.equals("QUIT")) {
              out.write("221 Bye\r\n");
              out.flush();
              break;
            }
          }
        } catch (Exception ignored) {
        }
      }
    });
  }

  @AfterAll
  static void stopMocks() throws Exception {
    if (mockTgServer != null) mockTgServer.stop(0);
    if (mockSmtpServer != null) mockSmtpServer.close();
    if (mockPool != null) mockPool.shutdownNow();
  }

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("app.admin.enabled", () -> "true");
    registry.add("app.admin.username", () -> ADMIN_USER);
    registry.add("app.admin.password-hash", () -> ADMIN_HASH);
    registry.add("server.servlet.session.cookie.secure", () -> "false");
    registry.add("app.telegram.dispatcher-enabled", () -> "false");
    registry.add("app.telegram.bot-token", () -> MOCK_BOT_TOKEN);
    registry.add("app.telegram.bot-username", () -> "sgunotice_test_bot");
    registry.add(
        "app.telegram.api-base-url",
        () -> "http://127.0.0.1:" + mockTgServer.getAddress().getPort());
    registry.add("app.telegram.allow-local-test-endpoint", () -> "true");
    registry.add("app.mail.enabled", () -> "true");
    registry.add("app.mail.host", () -> "127.0.0.1");
    registry.add("app.mail.port", () -> String.valueOf(mockSmtpServer.getLocalPort()));
    registry.add("app.mail.from-address", () -> "noreply@sgu.example");
    registry.add("app.mail.start-tls", () -> "false");
    registry.add("app.mail.ssl", () -> "false");
    registry.add("app.mail.public-base-url", () -> "http://127.0.0.1:5173");
  }

  @LocalServerPort int port;
  @Autowired JdbcTemplate jdbc;
  @Autowired SyncStore syncStore;
  @Autowired SyncDataRepository syncData;
  @Autowired PublicReadCache cache;
  @Autowired SubscriptionRepository subRepo;
  @Autowired SubscriptionNotificationService subService;
  @Autowired RuntimeSettingsService runtimeSettings;
  @Autowired DrlService drlService;
  @Autowired JsonMapper mapper;

  @BeforeEach
  @AfterEach
  void reset() {
    TG_MODE.set(200);
    TG_SENT_BODIES.clear();
    SMTP_SENT_DECODED.clear();
    subService.resetRateLimitForTests();
    jdbc.execute(
        "TRUNCATE TABLE runtime_integration_settings, subscriber_notification_deliveries, notification_subscription_faculties, notification_subscriptions, notification_outbox, notification_policies, admin_audit_events, processed_sync_batches, sync_cycle_posts, source_checkpoints, crawl_runs, announcement_revisions, announcements, source_faculties, sources, faculties RESTART IDENTITY CASCADE");
    runtimeSettings.invalidateCache();
  }

  @Test
  void personalTelegramAndEmailSubscriptionsFilterByFacultyAndDrlWithoutHistoricalSpam(
      @TempDir Path spoolDir) throws Exception {
    UUID cnttId = UUID.randomUUID();
    jdbc.update(
        "INSERT INTO faculties (id, faculty_key, name) VALUES (?, 'sgu-cntt', 'Công nghệ thông tin')",
        cnttId);
    UUID cnttSource = insertValidatedSource("src-cntt-sub", false, cnttId);

    // 1. Register Telegram user (ALL, CNTT) -> verify with 6-digit code
    SubscriptionReceiptView tgReq =
        subService.requestSubscription(
            new SubscriptionRequestInput(
                "TELEGRAM", "987654321", "ALL", List.of(cnttId), false, ""),
            "10.0.0.1");
    assertThat(tgReq.status()).isEqualTo("PENDING_VERIFY");
    assertThat(tgReq.maskedDestination()).isEqualTo("***4321");
    String tgCode = extractSixDigits(TG_SENT_BODIES.getLast());
    SubscriptionReceiptView tgActive =
        subService.verify(new SubscriptionVerifyInput(tgReq.subscriptionId(), tgCode, null));
    assertThat(tgActive.status()).isEqualTo("ACTIVE");

    // 2. Register Email user (DRL_ONLY, CNTT) -> verify via 1-click email link token
    SubscriptionReceiptView mailDrlReq =
        subService.requestSubscription(
            new SubscriptionRequestInput(
                "EMAIL", "student.drl@sgu.example", "DRL_ONLY", List.of(cnttId), false, ""),
            "10.0.0.2");
    assertThat(mailDrlReq.maskedDestination()).isEqualTo("st***@sgu.example");
    String verifyToken = extractQueryToken(SMTP_SENT_DECODED.getLast(), "verifySub");
    SubscriptionReceiptView mailDrlActive =
        subService.verify(new SubscriptionVerifyInput(null, null, verifyToken));
    assertThat(mailDrlActive.status()).isEqualTo("ACTIVE");

    // 3. Register Email user (ALL, commonOnly=true) -> must NOT receive CNTT-only posts
    SubscriptionReceiptView commonReq =
        subService.requestSubscription(
            new SubscriptionRequestInput(
                "EMAIL", "common.only@sgu.example", "ALL", List.of(), true, ""),
            "10.0.0.3");
    String commonToken = extractQueryToken(SMTP_SENT_DECODED.getLast(), "verifySub");
    subService.verify(new SubscriptionVerifyInput(null, null, commonToken));

    TG_SENT_BODIES.clear();
    SMTP_SENT_DECODED.clear();

    Instant now = Instant.now();
    Instant beforeSub = now.minusSeconds(7200);
    Instant afterSub = now.plusSeconds(2);

    // Sync round 1 (bootstrap): must NOT notify anyone
    // Sync round 2 (bootstrapped): 1 old post (ignored), 1 normal CNTT post, 1 +ĐRL CNTT post
    Deque<SourcePage> pages = new ArrayDeque<>();
    pages.add(
        new SourcePage(
            List.of(makePost("boot-1", "Bootstrap bài cũ", "Tin cũ", beforeSub)),
            null,
            SourcePage.Boundary.END_REPORTED,
            List.of()));
    pages.add(
        new SourcePage(
            List.of(
                makePost("old-1", "Bài trước mốc đăng ký", "Tin cũ", beforeSub),
                makePost(
                    "new-normal",
                    "Thông báo lịch học tuần sau",
                    "Sinh viên xem thời khóa biểu mới.",
                    afterSub),
                makePost(
                    "new-drl",
                    "Hội thảo kỹ năng AI cộng ĐRL",
                    "Sinh viên tham gia sẽ được cộng 5 điểm rèn luyện học kỳ 2.",
                    afterSub.plusSeconds(10))),
            null,
            SourcePage.Boundary.END_REPORTED,
            List.of()));

    SourceGateway fakeGateway =
        new SourceGateway() {
          @Override
          public Inspection inspect(SourceKind kind, URI url) {
            throw new UnsupportedOperationException();
          }

          @Override
          public Session open(SourceConfiguration cfg) {
            return new Session() {
              @Override
              public SourcePage fetch(String cursor) {
                return pages.removeFirst();
              }

              @Override
              public void close() {}
            };
          }
        };
    SyncProperties syncProps =
        new SyncProperties(
            false,
            spoolDir.toString(),
            6,
            20,
            10,
            java.time.Duration.ofMinutes(2),
            java.time.Duration.ofHours(1),
            java.time.Duration.ofMinutes(30),
            16 * 1024 * 1024L,
            "28591463417151325");
    SyncService syncService =
        new SyncService(
            syncStore,
            syncData,
            fakeGateway,
            new SyncSpool(syncProps, mapper),
            syncProps,
            Clock.fixed(Instant.now().minusSeconds(1), ZoneOffset.UTC),
            mapper,
            cache,
            null,
            subRepo);

    assertThat(syncService.run(cnttSource, false).status()).isEqualTo("SUCCESS");
    assertThat(subRepo.stats().pending()).isZero();

    assertThat(syncService.run(cnttSource, false).status()).isEqualTo("SUCCESS");
    // Only Telegram ALL CNTT user received 2 NEW_POST rows (normal + drl); commonOnly & DRL_ONLY
    // got 0 so far
    assertThat(subRepo.stats().pending()).isEqualTo(2);

    // Now run DRL classifier -> DRL_ONLY email subscriber receives ONLY the +ĐRL post!
    int classified = drlService.processBatch();
    assertThat(classified).isGreaterThanOrEqualTo(2);
    assertThat(subRepo.stats().pending()).isEqualTo(3);

    // Dispatch all 3 personal deliveries -> 2 Telegram + 1 Email (+ĐRL with 1-click unsub)
    TelegramDispatchReport report = subService.dispatchBatch();
    assertThat(report.sent()).isEqualTo(3);
    assertThat(TG_SENT_BODIES).hasSize(2);
    assertThat(SMTP_SENT_DECODED).hasSize(1);
    assertThat(SMTP_SENT_DECODED.getFirst())
        .contains("Hội thảo kỹ năng AI cộng ĐRL")
        .contains("?unsub=");
  }

  @Test
  void unsubscribeCancelsPendingDeliveriesAndTelegram403AutoUnsubscribesAndAdminMasksPii()
      throws Exception {
    UUID srcId = insertValidatedSource("src-common-unsub", true, null);
    SubscriptionReceiptView mailReq =
        subService.requestSubscription(
            new SubscriptionRequestInput(
                "EMAIL", "hungtin.test@gmail.com", "ALL", List.of(), true, ""),
            "10.0.1.1");
    String verifyToken = extractQueryToken(SMTP_SENT_DECODED.getLast(), "verifySub");
    subService.verify(new SubscriptionVerifyInput(null, null, verifyToken));

    SubscriptionReceiptView tgReq =
        subService.requestSubscription(
            new SubscriptionRequestInput("TELEGRAM", "555666777", "ALL", List.of(), true, ""),
            "10.0.1.2");
    String tgCode = extractSixDigits(TG_SENT_BODIES.getLast());
    subService.verify(new SubscriptionVerifyInput(tgReq.subscriptionId(), tgCode, null));

    // Enqueue 1 post for both active subscribers
    Instant after = Instant.now().plusSeconds(30);
    UUID annId = UUID.randomUUID();
    jdbc.update(
        """
        INSERT INTO announcements (
          id, source_id, external_id, title, content_text, content_state,
          canonical_url, published_at, first_seen_at, last_seen_at, content_hash, publication_precision
        ) VALUES (?, ?, 'ext-unsub-1', 'Tin mới toàn trường', 'Nội dung', 'PRESENT',
          'https://www.facebook.com/TruongDaihocSaiGon.SGU/posts/888', ?, ?, ?, ?, 'SECOND')
        """,
        annId,
        srcId,
        Timestamp.from(after),
        Timestamp.from(after),
        Timestamp.from(after),
        "a".repeat(64));
    subRepo.enqueueForNewPost(jdbc, annId, after, Instant.now().minusSeconds(1));
    assertThat(subRepo.stats().pending()).isEqualTo(2);

    // 1-click unsubscribe email user -> cancels their pending delivery immediately
    String unsubToken = subRepo.findById(mailReq.subscriptionId()).orElseThrow().unsubscribeToken();
    SubscriptionReceiptView unsubRes = subService.unsubscribe(unsubToken);
    assertThat(unsubRes.status()).isEqualTo("UNSUBSCRIBED");
    assertThat(subRepo.stats().cancelled()).isEqualTo(1);
    assertThat(subRepo.stats().pending()).isEqualTo(1);

    // Telegram user blocked the bot (403) -> delivery DEAD and subscription auto-UNSUBSCRIBED
    TG_MODE.set(403);
    TelegramDispatchReport rep = subService.dispatchBatch();
    assertThat(rep.dead()).isEqualTo(1);
    assertThat(subRepo.findById(tgReq.subscriptionId()).orElseThrow().status())
        .isEqualTo("UNSUBSCRIBED");

    // Admin API requires auth, returns masked PII only (never raw email or full chat ID)
    HttpClient http = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
    HttpResponse<String> unauth =
        http.send(
            HttpRequest.newBuilder(
                    URI.create("http://127.0.0.1:" + port + "/api/admin/notifications/summary"))
                .GET()
                .build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(unauth.statusCode()).isEqualTo(401);

    String csrf = fetchCsrf(http);
    loginAdmin(http, csrf);
    HttpResponse<String> summaryResp =
        http.send(
            HttpRequest.newBuilder(
                    URI.create("http://127.0.0.1:" + port + "/api/admin/notifications/summary"))
                .GET()
                .build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(summaryResp.statusCode()).isEqualTo(200);
    assertThat(summaryResp.body())
        .contains("hu***@gmail.com")
        .contains("***6777")
        .doesNotContain("hungtin.test@gmail.com")
        .doesNotContain("555666777");
  }

  @Test
  void rejectsUnreachableTelegramChatIdWrongCodeAndHoneypot() {
    // Honeypot filled -> 400
    org.assertj.core.api.Assertions.assertThatThrownBy(() ->
            subService.requestSubscription(
                new SubscriptionRequestInput(
                    "EMAIL", "bot@spam.example", "ALL", List.of(), true, "filled"),
                "10.0.2.1"))
        .isInstanceOf(OperationException.class)
        .extracting("status")
        .isEqualTo(400);

    // Telegram returns 403 (user didn't click Start on bot) -> 422 TELEGRAM_CHAT_UNREACHABLE
    TG_MODE.set(403);
    org.assertj.core.api.Assertions.assertThatThrownBy(() ->
            subService.requestSubscription(
                new SubscriptionRequestInput("TELEGRAM", "111222333", "ALL", List.of(), true, ""),
                "10.0.2.2"))
        .isInstanceOf(OperationException.class)
        .extracting("code")
        .isEqualTo("TELEGRAM_CHAT_UNREACHABLE");

    // Wrong 6-digit code -> 400 VERIFICATION_CODE_MISMATCH
    TG_MODE.set(200);
    SubscriptionReceiptView req =
        subService.requestSubscription(
            new SubscriptionRequestInput("TELEGRAM", "111222334", "ALL", List.of(), true, ""),
            "10.0.2.3");
    org.assertj.core.api.Assertions.assertThatThrownBy(() ->
            subService.verify(new SubscriptionVerifyInput(req.subscriptionId(), "000000", null)))
        .isInstanceOf(OperationException.class)
        .extracting("code")
        .isEqualTo("VERIFICATION_CODE_MISMATCH");
  }

  @Test
  void instantAsyncDispatchDeliversImmediatelyOnNewPostAndIncludesTodayWebsiteDayPrecision(
      @TempDir Path spoolDir) throws Exception {
    // Enable live dispatcher via RuntimeSettingsService (just like in /admin or dev.compose.yml)
    runtimeSettings.updateTelegram(
        new AdminIntegrationSettingsUpdate.TelegramInput(true, "sgunotice_test_bot", "", false),
        "test-admin");

    UUID srcId = insertValidatedSource("src-instant-web", true, null);
    SubscriptionReceiptView mailReq =
        subService.requestSubscription(
            new SubscriptionRequestInput(
                "EMAIL", "instant.student@sgu.example", "ALL", List.of(), true, ""),
            "10.0.9.1");
    String verifyToken = extractQueryToken(SMTP_SENT_DECODED.getLast(), "verifySub");
    subService.verify(new SubscriptionVerifyInput(null, null, verifyToken));
    SMTP_SENT_DECODED.clear();

    Instant now = Instant.now();
    Instant todayMidnightUtc = now.truncatedTo(java.time.temporal.ChronoUnit.DAYS);
    Deque<SourcePage> pages = new ArrayDeque<>();
    pages.add(
        new SourcePage(
            List.of(makePost("boot-inst", "Tin bootstrap", "Tin cũ", now.minusSeconds(86400))),
            null,
            SourcePage.Boundary.END_REPORTED,
            List.of()));
    pages.add(
        new SourcePage(
            List.of(
                new SourcePost(
                    "web-day-today",
                    URI.create("https://ctsv.sgu.edu.vn/thong-bao-hom-nay"),
                    "Thông báo Website ngày hôm nay (DAY precision)",
                    "Nội dung thông báo ngày hôm nay từ CTSV.",
                    ContentState.PRESENT,
                    todayMidnightUtc,
                    now.plusSeconds(2),
                    List.of(),
                    PublicationPrecision.DAY)),
            null,
            SourcePage.Boundary.END_REPORTED,
            List.of()));

    SourceGateway fakeGateway =
        new SourceGateway() {
          @Override
          public Inspection inspect(SourceKind kind, URI url) {
            throw new UnsupportedOperationException();
          }

          @Override
          public Session open(SourceConfiguration cfg) {
            return new Session() {
              @Override
              public SourcePage fetch(String cursor) {
                return pages.removeFirst();
              }

              @Override
              public void close() {}
            };
          }
        };
    SyncProperties syncProps =
        new SyncProperties(
            false,
            spoolDir.toString(),
            6,
            20,
            10,
            java.time.Duration.ofMinutes(2),
            java.time.Duration.ofHours(1),
            java.time.Duration.ofMinutes(30),
            16 * 1024 * 1024L,
            "28591463417151325");
    SyncService syncService =
        new SyncService(
            syncStore,
            syncData,
            fakeGateway,
            new SyncSpool(syncProps, mapper),
            syncProps,
            Clock.systemUTC(),
            mapper,
            cache,
            null,
            subRepo,
            subService);

    assertThat(syncService.run(srcId, false).status()).isEqualTo("SUCCESS");
    assertThat(SMTP_SENT_DECODED).isEmpty();

    // Ensure run 2's first_seen_at is strictly >= sub.activated_at under real systemUTC clock
    Thread.sleep(20);
    // Run 2 inserts today's DAY-precision website post -> MUST trigger instant async email without
    // calling dispatchBatch() manually!
    assertThat(syncService.run(srcId, false).inserted()).isEqualTo(1);
    long deadline = System.currentTimeMillis() + 5000;
    while (SMTP_SENT_DECODED.isEmpty() && System.currentTimeMillis() < deadline) {
      Thread.sleep(50);
    }
    assertThat(SMTP_SENT_DECODED).hasSize(1);
    assertThat(SMTP_SENT_DECODED.getFirst())
        .contains("Thông báo Website ngày hôm nay (DAY precision)");
  }

  @Test
  void emailUnsubscribeBySixDigitCodeRejectsUnregisteredAndCancelsActiveSubscription()
      throws Exception {
    HttpClient http = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();

    // 1. Unregistered email -> 404 SUBSCRIPTION_NOT_FOUND
    HttpResponse<String> notFound =
        http.send(
            HttpRequest.newBuilder(
                    URI.create(
                        "http://127.0.0.1:" + port + "/api/v1/subscriptions/unsubscribe-request"))
                .header("Content-Type", "application/json")
                .POST(
                    HttpRequest.BodyPublishers.ofString(
                        """
                        {"channel":"EMAIL","destination":"missing@gmail.com","scopeMode":"ALL","facultyIds":[],"commonOnly":true,"website":""}
                        """))
                .build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(notFound.statusCode()).isEqualTo(404);
    assertThat(mapper.readTree(notFound.body()).path("code").asString())
        .isEqualTo("SUBSCRIPTION_NOT_FOUND");

    // 2. Register & activate an email subscription
    HttpResponse<String> reqResp =
        http.send(
            HttpRequest.newBuilder(
                    URI.create("http://127.0.0.1:" + port + "/api/v1/subscriptions/request"))
                .header("Content-Type", "application/json")
                .POST(
                    HttpRequest.BodyPublishers.ofString(
                        """
                        {"channel":"EMAIL","destination":"unsub.code@gmail.com","scopeMode":"ALL","facultyIds":[],"commonOnly":true,"website":""}
                        """))
                .build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(reqResp.statusCode()).isEqualTo(202);
    String subId = mapper.readTree(reqResp.body()).path("subscriptionId").asString();
    String activateCode = extractSixDigits(SMTP_SENT_DECODED.getLast());

    HttpResponse<String> verifyResp =
        http.send(
            HttpRequest.newBuilder(
                    URI.create("http://127.0.0.1:" + port + "/api/v1/subscriptions/verify"))
                .header("Content-Type", "application/json")
                .POST(
                    HttpRequest.BodyPublishers.ofString(
                        "{\"subscriptionId\":\"" + subId + "\",\"code\":\"" + activateCode + "\"}"))
                .build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(verifyResp.statusCode()).isEqualTo(200);
    SMTP_SENT_DECODED.clear();

    // 3. Request unsubscribe 6-digit code -> 202 PENDING_UNSUBSCRIBE + email sent
    HttpResponse<String> unsubReq =
        http.send(
            HttpRequest.newBuilder(
                    URI.create(
                        "http://127.0.0.1:" + port + "/api/v1/subscriptions/unsubscribe-request"))
                .header("Content-Type", "application/json")
                .POST(
                    HttpRequest.BodyPublishers.ofString(
                        """
                        {"channel":"EMAIL","destination":"unsub.code@gmail.com","scopeMode":"ALL","facultyIds":[],"commonOnly":true,"website":""}
                        """))
                .build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(unsubReq.statusCode()).isEqualTo(202);
    assertThat(mapper.readTree(unsubReq.body()).path("status").asString())
        .isEqualTo("PENDING_UNSUBSCRIBE");
    assertThat(SMTP_SENT_DECODED).hasSize(1);
    String unsubCode = extractSixDigits(SMTP_SENT_DECODED.getFirst());

    // 4. Wrong code -> 400 VERIFICATION_CODE_MISMATCH (subscription remains ACTIVE)
    String wrongCode = "000000".equals(unsubCode) ? "111111" : "000000";
    HttpResponse<String> badVerify =
        http.send(
            HttpRequest.newBuilder(
                    URI.create(
                        "http://127.0.0.1:" + port + "/api/v1/subscriptions/unsubscribe-verify"))
                .header("Content-Type", "application/json")
                .POST(
                    HttpRequest.BodyPublishers.ofString(
                        "{\"subscriptionId\":\"" + subId + "\",\"code\":\"" + wrongCode + "\"}"))
                .build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(badVerify.statusCode()).isEqualTo(400);

    // 5. Right 6-digit code -> 200 UNSUBSCRIBED
    HttpResponse<String> okVerify =
        http.send(
            HttpRequest.newBuilder(
                    URI.create(
                        "http://127.0.0.1:" + port + "/api/v1/subscriptions/unsubscribe-verify"))
                .header("Content-Type", "application/json")
                .POST(
                    HttpRequest.BodyPublishers.ofString(
                        "{\"subscriptionId\":\"" + subId + "\",\"code\":\"" + unsubCode + "\"}"))
                .build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(okVerify.statusCode()).isEqualTo(200);
    assertThat(mapper.readTree(okVerify.body()).path("status").asString())
        .isEqualTo("UNSUBSCRIBED");

    // 6. Calling unsubscribe-request again after unsubscribing -> 404 SUBSCRIPTION_NOT_FOUND
    HttpResponse<String> alreadyGone =
        http.send(
            HttpRequest.newBuilder(
                    URI.create(
                        "http://127.0.0.1:" + port + "/api/v1/subscriptions/unsubscribe-request"))
                .header("Content-Type", "application/json")
                .POST(
                    HttpRequest.BodyPublishers.ofString(
                        """
                        {"channel":"EMAIL","destination":"unsub.code@gmail.com","scopeMode":"ALL","facultyIds":[],"commonOnly":true,"website":""}
                        """))
                .build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(alreadyGone.statusCode()).isEqualTo(404);
  }

  @Test
  void subscriberWithIncludeCommonFalseReceivesOnlySelectedExternalChannelPosts() throws Exception {
    UUID extChannelId = UUID.randomUUID();
    jdbc.update(
        "INSERT INTO faculties (id, faculty_key, name) VALUES (?, 'ext-it', 'Hỏi Dân IT')",
        extChannelId);
    UUID commonSource = insertValidatedSource("src-school-wide", true, null);
    UUID extSource = insertValidatedSource("src-ext-only", false, extChannelId);

    SubscriptionReceiptView extReq =
        subService.requestSubscription(
            new SubscriptionRequestInput(
                "EMAIL", "ext.only@sgu.example", "ALL", List.of(extChannelId), false, false, ""),
            "10.0.5.1");
    String verifyToken = extractQueryToken(SMTP_SENT_DECODED.getLast(), "verifySub");
    subService.verify(new SubscriptionVerifyInput(null, null, verifyToken));
    SMTP_SENT_DECODED.clear();

    Instant after = Instant.now().plusSeconds(30);
    UUID schoolPost = UUID.randomUUID();
    UUID extPost = UUID.randomUUID();
    jdbc.update(
        """
        INSERT INTO announcements (
          id, source_id, external_id, title, content_text, content_state,
          canonical_url, published_at, first_seen_at, last_seen_at, content_hash, publication_precision
        ) VALUES (?, ?, 'ext-school-1', 'Tin toàn trường', 'Nội dung trường', 'PRESENT',
          'https://www.facebook.com/src-school-wide/posts/1', ?, ?, ?, ?, 'SECOND')
        """,
        schoolPost,
        commonSource,
        Timestamp.from(after),
        Timestamp.from(after),
        Timestamp.from(after),
        "b".repeat(64));
    jdbc.update(
        """
        INSERT INTO announcements (
          id, source_id, external_id, title, content_text, content_state,
          canonical_url, published_at, first_seen_at, last_seen_at, content_hash, publication_precision
        ) VALUES (?, ?, 'ext-channel-1', 'Tin kênh ngoài trường', 'Nội dung Hỏi Dân IT', 'PRESENT',
          'https://www.facebook.com/src-ext-only/posts/2', ?, ?, ?, ?, 'SECOND')
        """,
        extPost,
        extSource,
        Timestamp.from(after),
        Timestamp.from(after),
        Timestamp.from(after),
        "c".repeat(64));

    assertThat(subRepo.enqueueForNewPost(jdbc, schoolPost, after, Instant.now())).isZero();
    assertThat(subRepo.enqueueForNewPost(jdbc, extPost, after, Instant.now())).isEqualTo(1);

    TelegramDispatchReport rep = subService.dispatchBatch();
    assertThat(rep.sent()).isEqualTo(1);
    assertThat(SMTP_SENT_DECODED).hasSize(1);
    assertThat(SMTP_SENT_DECODED.getFirst())
        .contains("Tin kênh ngoài trường")
        .doesNotContain("Tin toàn trường");
  }

  private UUID insertValidatedSource(String key, boolean universityWide, UUID facultyId) {
    UUID id = UUID.randomUUID();
    jdbc.update(
        """
        INSERT INTO sources (id, source_key, kind, name, url, enabled, university_wide, validated_at, config_version)
        VALUES (?, ?, 'FACEBOOK_PAGE', ?, ?, true, ?, now(), 1)
        """,
        id,
        key,
        "Nguồn " + key,
        "https://www.facebook.com/" + key,
        universityWide);
    if (facultyId != null) {
      jdbc.update(
          "INSERT INTO source_faculties (source_id, faculty_id) VALUES (?, ?)", id, facultyId);
    }
    return id;
  }

  private static SourcePost makePost(
      String extId, String title, String content, Instant published) {
    return new SourcePost(
        extId,
        URI.create("https://www.facebook.com/src/posts/" + extId),
        title,
        content,
        ContentState.PRESENT,
        published,
        published,
        List.of(),
        PublicationPrecision.SECOND);
  }

  private static String extractSixDigits(String text) {
    int sep = text.indexOf("\n\n");
    String target = sep >= 0 ? text.substring(sep + 2) : text;
    Matcher m = Pattern.compile("\\b([0-9]{6})\\b").matcher(target);
    assertThat(m.find()).isTrue();
    return m.group(1);
  }

  private static String extractQueryToken(String text, String param) {
    Matcher m = Pattern.compile(param + "=([A-Za-z0-9_-]+)").matcher(text);
    assertThat(m.find()).isTrue();
    return m.group(1);
  }

  private String fetchCsrf(HttpClient http) throws Exception {
    HttpResponse<String> resp =
        http.send(
            HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/admin/auth/csrf"))
                .GET()
                .build(),
            HttpResponse.BodyHandlers.ofString());
    JsonNode node = mapper.readTree(resp.body());
    return node.path("token").asString();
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
