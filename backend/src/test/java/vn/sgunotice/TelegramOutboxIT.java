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
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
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
class TelegramOutboxIT {
  private static final String ADMIN_USER = "tg-it-admin";
  private static final String ADMIN_PASS = "TelegramAdminPass_2026_Secret";
  private static final String ADMIN_HASH =
      PasswordEncoderFactories.createDelegatingPasswordEncoder().encode(ADMIN_PASS);
  private static final String MOCK_BOT_TOKEN = "987654321:BBMockSecretTelegramTokenForIT99999";
  private static final AtomicInteger MOCK_MODE = new AtomicInteger(200);
  private static final AtomicInteger MOCK_MSG_SEQ = new AtomicInteger(1000);
  private static final AtomicInteger MOCK_CALLS = new AtomicInteger(0);
  private static HttpServer mockServer;
  private static ExecutorService mockExecutor;

  @BeforeAll
  static void startMockTelegramServer() throws Exception {
    mockServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    mockExecutor = Executors.newFixedThreadPool(2);
    mockServer.setExecutor(mockExecutor);
    mockServer.createContext(
        "/",
        exchange -> {
          exchange.getRequestBody().readAllBytes();
          MOCK_CALLS.incrementAndGet();
          int mode = MOCK_MODE.get();
          if (mode == 999) {
            try {
              Thread.sleep(1500);
            } catch (InterruptedException ignored) {
              Thread.currentThread().interrupt();
            }
          }
          int status;
          String body;
          switch (mode) {
            case 200 -> {
              status = 200;
              body =
                  "{\"ok\":true,\"result\":{\"message_id\":"
                      + MOCK_MSG_SEQ.incrementAndGet()
                      + "}}";
            }
            case 429 -> {
              status = 429;
              body = "{\"ok\":false,\"parameters\":{\"retry_after\":120}}";
            }
            case 403 -> {
              status = 403;
              body = "{\"ok\":false,\"description\":\"Forbidden: bot was kicked\"}";
            }
            default -> {
              status = 500;
              body = "{\"ok\":false}";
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
    mockServer.start();
  }

  @AfterAll
  static void stopMockTelegramServer() {
    if (mockServer != null) {
      mockServer.stop(0);
    }
    if (mockExecutor != null) {
      mockExecutor.shutdownNow();
    }
  }

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("app.admin.enabled", () -> "true");
    registry.add("app.admin.username", () -> ADMIN_USER);
    registry.add("app.admin.password-hash", () -> ADMIN_HASH);
    registry.add("server.servlet.session.cookie.secure", () -> "false");
    registry.add("app.public-config.telegram-enabled", () -> "true");
    registry.add("app.public-config.telegram-channel-url", () -> "https://t.me/sgu_test_channel");
    registry.add("app.telegram.dispatcher-enabled", () -> "false");
    registry.add("app.telegram.target-key", () -> "sgu-public-channel");
    registry.add("app.telegram.bot-token", () -> MOCK_BOT_TOKEN);
    registry.add("app.telegram.chat-id", () -> "@sgu_test_channel");
    registry.add(
        "app.telegram.api-base-url", () -> "http://127.0.0.1:" + mockServer.getAddress().getPort());
    registry.add("app.telegram.allow-local-test-endpoint", () -> "true");
    registry.add("app.telegram.max-attempts", () -> "2");
    registry.add("app.telegram.request-timeout", () -> "PT0.4S");
  }

  @LocalServerPort int port;
  @Autowired JdbcTemplate jdbc;
  @Autowired SyncStore syncStore;
  @Autowired SyncDataRepository syncData;
  @Autowired PublicReadCache cache;
  @Autowired TelegramOutboxRepository outboxRepo;
  @Autowired TelegramOutboxService outboxService;
  @Autowired RuntimeSettingsService runtimeSettings;
  @Autowired JsonMapper mapper;

  @BeforeEach
  void cleanTables() {
    MOCK_MODE.set(200);
    MOCK_CALLS.set(0);
    jdbc.execute(
        "TRUNCATE TABLE runtime_integration_settings, notification_outbox, notification_policies, admin_audit_events, processed_sync_batches, sync_cycle_posts, source_checkpoints, crawl_runs, announcement_revisions, announcements, source_faculties, sources, faculties RESTART IDENTITY CASCADE");
    runtimeSettings.invalidateCache();
  }

  @Test
  void noHistoricalSpamOnBootstrapPreCutoffOrMissingDateAndIdempotentOnNewPost(
      @TempDir Path spoolDir) {
    Instant cutoff = Instant.parse("2026-04-15T02:00:00Z");
    outboxRepo.upsertPolicy("sgu-public-channel", true, cutoff);

    UUID sourceId = insertValidatedSource("src-tg-sync");
    List<SourcePost> initialPosts =
        List.of(
            post("ext-boot-1", cutoff.plusSeconds(60), "Bootstrap post after cutoff"),
            post("ext-boot-2", cutoff.minusSeconds(3600), "Bootstrap post before cutoff"));
    AtomicInteger runCount = new AtomicInteger(0);
    SourceGateway fakeGateway =
        new SourceGateway() {
          @Override
          public Inspection inspect(SourceKind kind, URI url) {
            throw new UnsupportedOperationException();
          }

          @Override
          public Session open(SourceConfiguration source) {
            int round = runCount.incrementAndGet();
            return new Session() {
              @Override
              public SourcePage fetch(String cursor) {
                if (round == 1) {
                  return new SourcePage(
                      initialPosts, null, SourcePage.Boundary.END_REPORTED, List.of());
                }
                List<SourcePost> pollPosts =
                    List.of(
                        post("ext-new-after", cutoff.plusSeconds(600), "Brand new eligible post"),
                        post("ext-new-before", cutoff.minusSeconds(120), "Old post before cutoff"),
                        post("ext-new-nodate", null, "Post with missing publishedAt"),
                        initialPosts.getFirst());
                return new SourcePage(pollPosts, null, SourcePage.Boundary.END_REPORTED, List.of());
              }

              @Override
              public void close() {}
            };
          }
        };

    Clock fixedClock = Clock.fixed(cutoff.plusSeconds(700), ZoneOffset.UTC);
    SyncProperties syncProps =
        new SyncProperties(
            false,
            spoolDir.toString(),
            6,
            20,
            10,
            Duration.ofMinutes(2),
            Duration.ofHours(1),
            Duration.ofMinutes(30),
            16 * 1024 * 1024L,
            "28591463417151325");
    SyncService syncService =
        new SyncService(
            syncStore,
            syncData,
            fakeGateway,
            new SyncSpool(syncProps, mapper),
            syncProps,
            fixedClock,
            mapper,
            cache,
            outboxRepo);

    // Round 1: initial bootstrap MUST create 0 outbox rows even though post is after cutoff
    SyncReport r1 = syncService.run(sourceId, false);
    assertThat(r1.status()).isEqualTo("SUCCESS");
    assertThat(outboxRepo.stats().pending()).isEqualTo(0);

    // Round 2: bootstrapped poll -> ONLY ext-new-after is eligible (not pre-cutoff, not
    // missing-date)
    SyncReport r2 = syncService.run(sourceId, false);
    assertThat(r2.status()).isEqualTo("SUCCESS");
    assertThat(outboxRepo.stats().pending()).isEqualTo(1);
    List<TelegramOutboxItemView> items = outboxService.listOutbox("PENDING");
    assertThat(items).hasSize(1);
    assertThat(items.getFirst().label()).contains("Brand new eligible post");

    // Round 3: re-seeing same post must NOT create duplicate outbox row
    SyncReport r3 = syncService.run(sourceId, false);
    assertThat(r3.status()).isEqualTo("SUCCESS");
    assertThat(outboxRepo.stats().pending()).isEqualTo(1);
  }

  @Test
  void dispatcherHandlesSent429RetryDeadTimeoutUncertainExpiredLeaseAndTokenRedaction() {
    Instant now = Instant.now();
    outboxRepo.upsertPolicy("sgu-public-channel", true, now.minusSeconds(3600));
    UUID sourceId = insertValidatedSource("src-tg-dispatch");

    UUID idSent = insertAnnouncementAndOutbox(sourceId, "p-sent", now, "PENDING", 0);
    MOCK_MODE.set(200);
    TelegramDispatchReport rep1 = outboxService.dispatchBatch();
    assertThat(rep1.sent()).isEqualTo(1);
    assertThat(outboxRepo.findOutboxById(idSent).orElseThrow().state()).isEqualTo("SENT");
    assertThat(outboxRepo.findOutboxById(idSent).orElseThrow().messageId()).isNotBlank();

    // 429 -> RETRY on attempt 1, then DEAD on attempt 2 (maxAttempts=2)
    UUID idRl = insertAnnouncementAndOutbox(sourceId, "p-429", now, "PENDING", 0);
    MOCK_MODE.set(429);
    TelegramDispatchReport rep2 = outboxService.dispatchBatch();
    assertThat(rep2.retried()).isEqualTo(1);
    var rlRow = outboxRepo.findOutboxById(idRl).orElseThrow();
    assertThat(rlRow.state()).isEqualTo("RETRY");
    assertThat(rlRow.lastErrorCode()).isEqualTo("TELEGRAM_RATE_LIMITED");
    assertThat(rlRow.nextAttemptAt()).isAfter(now.plusSeconds(100));

    // Make retry due immediately and hit 429 again -> DEAD
    jdbc.update(
        "UPDATE notification_outbox SET next_attempt_at = ? WHERE id = ?",
        Timestamp.from(now.minusSeconds(5)),
        idRl);
    TelegramDispatchReport rep3 = outboxService.dispatchBatch();
    assertThat(rep3.dead()).isEqualTo(1);
    assertThat(outboxRepo.findOutboxById(idRl).orElseThrow().state()).isEqualTo("DEAD");

    // Timeout -> UNCERTAIN (and never auto-retried on next sweep)
    UUID idTimeout = insertAnnouncementAndOutbox(sourceId, "p-timeout", now, "PENDING", 0);
    MOCK_MODE.set(999);
    TelegramDispatchReport rep4 = outboxService.dispatchBatch();
    assertThat(rep4.uncertain()).isEqualTo(1);
    var timeoutRow = outboxRepo.findOutboxById(idTimeout).orElseThrow();
    assertThat(timeoutRow.state()).isEqualTo("UNCERTAIN");
    assertThat(timeoutRow.lastErrorCode()).isEqualTo("TELEGRAM_TIMEOUT_UNCERTAIN");
    int callsBefore = MOCK_CALLS.get();
    outboxService.dispatchBatch();
    assertThat(MOCK_CALLS.get()).isEqualTo(callsBefore);

    // Permanent 403 -> DEAD immediately
    UUID idForbidden = insertAnnouncementAndOutbox(sourceId, "p-403", now, "PENDING", 0);
    MOCK_MODE.set(403);
    TelegramDispatchReport rep5 = outboxService.dispatchBatch();
    assertThat(rep5.dead()).isEqualTo(1);
    assertThat(outboxRepo.findOutboxById(idForbidden).orElseThrow().lastErrorCode())
        .isEqualTo("TELEGRAM_FORBIDDEN");

    // Expired lease -> reclaimed to UNCERTAIN (not blindly re-sent)
    UUID idExpired = insertAnnouncementAndOutbox(sourceId, "p-expired", now, "PENDING", 0);
    jdbc.update(
        "UPDATE notification_outbox SET state='PROCESSING', lease_owner='dead-worker', lease_until=? WHERE id=?",
        Timestamp.from(now.minusSeconds(60)),
        idExpired);
    MOCK_MODE.set(200);
    TelegramDispatchReport rep6 = outboxService.dispatchBatch();
    assertThat(rep6.reclaimedToUncertain()).isEqualTo(1);
    var expRow = outboxRepo.findOutboxById(idExpired).orElseThrow();
    assertThat(expRow.state()).isEqualTo("UNCERTAIN");
    assertThat(expRow.lastErrorCode()).isEqualTo("WORKER_LEASE_EXPIRED");

    // Verify bot token never appears anywhere in DB error codes
    Integer leaked =
        jdbc.queryForObject(
            "SELECT count(*) FROM notification_outbox WHERE last_error_code LIKE ? OR message_id LIKE ?",
            Integer.class,
            "%" + MOCK_BOT_TOKEN + "%",
            "%" + MOCK_BOT_TOKEN + "%");
    assertThat(leaked).isZero();
  }

  @Test
  void concurrentWorkersNeverClaimTheSameOutboxRow() throws Exception {
    Instant now = Instant.now();
    outboxRepo.upsertPolicy("sgu-public-channel", true, now.minusSeconds(3600));
    UUID sourceId = insertValidatedSource("src-tg-concurrent");
    for (int i = 0; i < 6; i++) {
      insertAnnouncementAndOutbox(sourceId, "p-conc-" + i, now, "PENDING", 0);
    }

    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      CountDownLatch start = new CountDownLatch(1);
      Callable<List<UUID>> claimer1 =
          () -> {
            start.await();
            return outboxRepo.claimDue("worker-A", now, now.plusSeconds(120), 4).stream()
                .map(TelegramOutboxCandidate::outboxId)
                .toList();
          };
      Callable<List<UUID>> claimer2 =
          () -> {
            start.await();
            return outboxRepo.claimDue("worker-B", now, now.plusSeconds(120), 4).stream()
                .map(TelegramOutboxCandidate::outboxId)
                .toList();
          };
      Future<List<UUID>> f1 = pool.submit(claimer1);
      Future<List<UUID>> f2 = pool.submit(claimer2);
      start.countDown();
      List<UUID> ids1 = f1.get(10, TimeUnit.SECONDS);
      List<UUID> ids2 = f2.get(10, TimeUnit.SECONDS);

      Set<UUID> combined = new HashSet<>(ids1);
      combined.addAll(ids2);
      assertThat(combined).hasSize(ids1.size() + ids2.size());
      assertThat(combined).hasSize(6);
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  void adminTelegramEndpointsEnforceAuthCsrfNeverLeakTokenAndSupportTestMessage() throws Exception {
    HttpClient http = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();

    // Unauthenticated status -> 401
    HttpResponse<String> unauth =
        http.send(
            HttpRequest.newBuilder(uri("/api/admin/telegram/status")).GET().build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(unauth.statusCode()).isEqualTo(401);

    // Sign in with CSRF
    String csrf = fetchCsrf(http);
    String form =
        "username="
            + URLEncoder.encode(ADMIN_USER, StandardCharsets.UTF_8)
            + "&password="
            + URLEncoder.encode(ADMIN_PASS, StandardCharsets.UTF_8);
    HttpResponse<String> login =
        http.send(
            HttpRequest.newBuilder(uri("/api/admin/auth/login"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("X-CSRF-TOKEN", csrf)
                .POST(HttpRequest.BodyPublishers.ofString(form))
                .build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(login.statusCode()).isEqualTo(200);

    // Missing CSRF on policy update -> 403
    HttpResponse<String> noCsrf =
        http.send(
            HttpRequest.newBuilder(uri("/api/admin/telegram/policy"))
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString("{\"enabled\":true}"))
                .build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(noCsrf.statusCode()).isEqualTo(403);

    // Enable policy with CSRF
    String authCsrf = fetchCsrf(http);
    HttpResponse<String> enable =
        http.send(
            HttpRequest.newBuilder(uri("/api/admin/telegram/policy"))
                .header("Content-Type", "application/json")
                .header("X-CSRF-TOKEN", authCsrf)
                .PUT(
                    HttpRequest.BodyPublishers.ofString(
                        "{\"enabled\":true,\"activateFrom\":\"2026-04-15T00:00:00Z\"}"))
                .build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(enable.statusCode()).isEqualTo(200);
    assertThat(enable.body()).doesNotContain(MOCK_BOT_TOKEN);
    JsonNode policyNode = mapper.readTree(enable.body());
    assertThat(policyNode.path("enabled").asBoolean()).isTrue();
    assertThat(policyNode.path("botConfigured").asBoolean()).isTrue();
    assertThat(policyNode.path("publicCtaEnabled").asBoolean()).isTrue();
    assertThat(policyNode.path("publicChannelUrl").asString())
        .isEqualTo("https://t.me/sgu_test_channel");

    // Send protected test message via mock Telegram server
    MOCK_MODE.set(200);
    HttpResponse<String> testMsg =
        http.send(
            HttpRequest.newBuilder(uri("/api/admin/telegram/test-message"))
                .header("X-CSRF-TOKEN", authCsrf)
                .POST(HttpRequest.BodyPublishers.noBody())
                .build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(testMsg.statusCode()).isEqualTo(200);
    assertThat(testMsg.body()).doesNotContain(MOCK_BOT_TOKEN);
    assertThat(mapper.readTree(testMsg.body()).path("delivered").asBoolean()).isTrue();

    // Public config exposes CTA cleanly without any bot token
    HttpResponse<String> pub =
        http.send(
            HttpRequest.newBuilder(uri("/api/v1/public-config")).GET().build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(pub.statusCode()).isEqualTo(200);
    assertThat(pub.body())
        .contains("\"telegramEnabled\":true")
        .contains("https://t.me/sgu_test_channel")
        .doesNotContain(MOCK_BOT_TOKEN);
  }

  private String fetchCsrf(HttpClient http) throws Exception {
    HttpResponse<String> res =
        http.send(
            HttpRequest.newBuilder(uri("/api/admin/auth/csrf")).GET().build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(res.statusCode()).isEqualTo(200);
    return mapper.readTree(res.body()).path("token").asString();
  }

  private URI uri(String path) {
    return URI.create("http://127.0.0.1:" + port + path);
  }

  private UUID insertValidatedSource(String key) {
    UUID id = UUID.randomUUID();
    jdbc.update(
        "INSERT INTO sources(id, source_key, name, kind, url, university_wide, enabled, validated_at, external_provider_id, config_version) VALUES (?, ?, 'Trường ĐH Sài Gòn', 'FACEBOOK_PAGE', 'https://www.facebook.com/TruongDaihocSaiGon.SGU', true, true, now(), ?, 1)",
        id,
        key,
        String.valueOf(1000000000L + Math.abs(key.hashCode())));
    return id;
  }

  private UUID insertAnnouncementAndOutbox(
      UUID sourceId, String extId, Instant now, String state, int attempts) {
    UUID annId = UUID.randomUUID();
    UUID outboxId = UUID.randomUUID();
    String hash = String.format("%064x", Math.abs((sourceId.toString() + extId).hashCode()));
    jdbc.update(
        "INSERT INTO announcements(id, source_id, external_id, canonical_url, title, content_text, media_references, content_state, content_hash, published_at, first_seen_at, last_seen_at, publication_precision) VALUES (?, ?, ?, 'https://www.facebook.com/TruongDaihocSaiGon.SGU/posts/1', 'Thông báo test', 'Nội dung chi tiết thông báo test.', '[]'::jsonb, 'PRESENT', ?, ?, ?, ?, 'SECOND')",
        annId,
        sourceId,
        extId,
        hash,
        Timestamp.from(now),
        Timestamp.from(now),
        Timestamp.from(now));
    jdbc.update(
        "INSERT INTO notification_outbox(id, announcement_id, event_type, target_key, state, attempts, created_at, next_attempt_at) VALUES (?, ?, 'NEW_POST', 'sgu-public-channel', ?, ?, ?, ?)",
        outboxId,
        annId,
        state,
        attempts,
        Timestamp.from(now),
        Timestamp.from(now.minusSeconds(1)));
    return outboxId;
  }

  private static SourcePost post(String extId, Instant published, String text) {
    return new SourcePost(
        extId,
        URI.create("https://www.facebook.com/TruongDaihocSaiGon.SGU/posts/" + extId),
        text,
        text,
        ContentState.PRESENT,
        published,
        Instant.parse("2026-04-15T02:15:00Z"),
        List.of(),
        published == null ? PublicationPrecision.UNKNOWN : PublicationPrecision.SECOND);
  }
}
