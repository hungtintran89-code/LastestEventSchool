package vn.sgunotice;

import static org.assertj.core.api.Assertions.*;

import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.test.context.*;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.sgunotice.service.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("data")
class DrlApiIT {
  static final String PASSWORD = "Public-test-only-drl-password";
  static final String HASH =
      PasswordEncoderFactories.createDelegatingPasswordEncoder().encode(PASSWORD);

  @DynamicPropertySource
  static void props(DynamicPropertyRegistry r) {
    r.add("app.admin.enabled", () -> "true");
    r.add("app.admin.username", () -> "drl-test-admin");
    r.add("app.admin.password-hash", () -> HASH);
    r.add("server.servlet.session.cookie.secure", () -> "false");
    r.add("app.drl.enabled", () -> "false");
  }

  @Autowired JdbcTemplate jdbc;
  @Autowired DrlService drl;
  @Autowired Environment env;
  @Autowired JsonMapper json;
  @Autowired jakarta.persistence.EntityManager entityManager;
  @Autowired org.springframework.transaction.PlatformTransactionManager transactions;
  UUID source;
  HttpClient client;

  @BeforeEach
  void setup() {
    jdbc.execute(
        "TRUNCATE processed_sync_batches,sync_cycle_posts,admin_audit_events,notification_outbox,notification_policies,source_checkpoints,crawl_runs,announcement_revisions,announcements,source_faculties,sources,faculties CASCADE");
    source = UUID.randomUUID();
    jdbc.update(
        "INSERT INTO sources(id,source_key,name,kind,url,university_wide) VALUES(?,?,?,'FACEBOOK_PAGE','https://example.invalid/page',true)",
        source,
        source.toString(),
        "DRL test source");
    client =
        HttpClient.newBuilder()
            .cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL))
            .connectTimeout(Duration.ofSeconds(5))
            .build();
  }

  @AfterEach
  void close() {
    client.close();
  }

  UUID post(String text, String state, int age) {
    UUID id = UUID.randomUUID();
    jdbc.update(
        """
        INSERT INTO announcements(id,source_id,external_id,canonical_url,content_text,content_state,content_hash,first_seen_at,last_seen_at)
        VALUES(?,?,?,'https://example.invalid/post',?,?,?,now()-(?*interval '1 second'),now())
        """,
        id,
        source,
        id.toString(),
        text,
        state,
        "a".repeat(64),
        age);
    return id;
  }

  HttpResponse<String> request(String method, String path, String token, String body, String type)
      throws Exception {
    var b =
        HttpRequest.newBuilder(
                URI.create(
                    "http://127.0.0.1:" + env.getRequiredProperty("local.server.port") + path))
            .timeout(Duration.ofSeconds(20));
    if (token != null) b.header("X-CSRF-TOKEN", token);
    if (body != null) b.header("Content-Type", type);
    return client.send(
        b.method(
                method,
                body == null
                    ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(body))
            .build(),
        HttpResponse.BodyHandlers.ofString());
  }

  JsonNode get(String path) throws Exception {
    var r = request("GET", path, null, null, null);
    assertThat(r.statusCode()).as(r.body()).isEqualTo(200);
    return json.readTree(r.body());
  }

  long version(UUID id) {
    return jdbc.queryForObject("SELECT drl_version FROM announcements WHERE id=?", Long.class, id);
  }

  @Test
  void filtersBeforePaginationAndBindsCursorToDrlScope() throws Exception {
    for (int i = 0; i < 25; i++) post("Thông báo học phí", "PRESENT", i + 1);
    for (int i = 0; i < 5; i++) post("Tham gia được cộng ĐRL.", "PRESENT", 100 + i);
    post("Hướng dẫn chấm điểm rèn luyện.", "PRESENT", 2);
    post("", "NO_CAPTION", 3);
    assertThat(drl.processBatch()).isEqualTo(32);
    assertThat(drl.processBatch()).isZero();
    var page = get("/api/v1/announcements?drlOnly=true&limit=2");
    assertThat(page.path("items").size()).isEqualTo(2);
    assertThat(page.path("items").get(0).path("hasDrl").asBoolean()).isTrue();
    String cursor = page.path("nextCursor").asString();
    var next = get("/api/v1/announcements?drlOnly=true&limit=2&cursor=" + cursor);
    assertThat(next.path("items").get(0).path("id").asString())
        .isNotEqualTo(page.path("items").get(1).path("id").asString());
    assertThat(
            request("GET", "/api/v1/announcements?cursor=" + cursor, null, null, null).statusCode())
        .isEqualTo(400);
    assertThat(request("GET", "/api/v1/announcements?drlOnly=yes", null, null, null).statusCode())
        .isEqualTo(400);
    UUID faculty = UUID.randomUUID();
    jdbc.update(
        "INSERT INTO faculties(id,faculty_key,name) VALUES(?,?,'A')", faculty, faculty.toString());
    assertThat(get("/api/v1/announcements?drlOnly=true&facultyId=" + faculty).path("items").size())
        .isEqualTo(5);
    assertThat(
            get("/api/v1/announcements?drlOnly=true&facultyId=" + faculty + "&includeCommon=false")
                .path("items")
                .size())
        .isZero();
    assertThat(get("/api/v1/announcements?drlOnly=true&commonOnly=true").path("items").size())
        .isEqualTo(5);
    jdbc.update("UPDATE sources SET university_wide=false WHERE id=?", source);
    assertThat(get("/api/v1/announcements?drlOnly=true&facultyId=" + faculty).path("items").size())
        .isZero();
  }

  @Test
  void manualDecisionSurvivesPollingButIsHiddenImmediatelyWhenContentChanges() throws Exception {
    UUID id = post("Thông tin hoạt động sinh viên.", "PRESENT", 1);
    drl.processBatch();
    drl.review(
        id,
        new DrlService.ReviewInput(
            true, "Admin xác minh điều kiện tại bài gốc", "a".repeat(64), version(id), false),
        "test-admin");
    assertThat(drl.processBatch()).isZero();
    assertThat(get("/api/v1/announcements?drlOnly=true").path("items").size()).isEqualTo(1);
    long old = version(id);
    jdbc.update(
        "UPDATE announcements SET content_text='Hoạt động không cộng ĐRL',content_hash=? WHERE id=?",
        "b".repeat(64),
        id);
    assertThat(get("/api/v1/announcements?drlOnly=true").path("items").size()).isZero();
    assertThat(get("/api/v1/announcements").path("items").get(0).path("hasDrl").isNull()).isTrue();
    assertThat(drl.processBatch()).isEqualTo(1);
    assertThat(drl.processBatch()).isZero();
    assertThat(drl.list("REVIEW", 0).items()).hasSize(1);
    assertThatThrownBy(() ->
            drl.review(
                id,
                new DrlService.ReviewInput(
                    true, "stale old conclusion", "a".repeat(64), old, false),
                "test-admin"))
        .isInstanceOf(OperationException.class)
        .hasMessage("STALE_DRL_REVIEW");
    drl.review(
        id,
        new DrlService.ReviewInput(null, null, "b".repeat(64), version(id), true),
        "test-admin");
    assertThat(get("/api/v1/announcements").path("items").get(0).path("hasDrl").asBoolean())
        .isFalse();
  }

  @Test
  void boundedConcurrentWorkersDoNotClassifyTheSameRowTwice() throws Exception {
    for (int i = 0; i < 120; i++) post("Tham gia được cộng ĐRL.", "PRESENT", i + 1);
    try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
      var results =
          executor.invokeAll(List.<Callable<Integer>>of(drl::processBatch, drl::processBatch));
      int total = 0;
      for (var r : results) {
        int count = r.get();
        assertThat(count).isBetween(0, 50);
        total += count;
      }
      total += drl.processBatch();
      assertThat(total).isEqualTo(120);
    }
    assertThat(jdbc.queryForObject("SELECT sum(drl_version) FROM announcements", Long.class))
        .isEqualTo(120);
    assertThat(drl.processBatch()).isZero();
  }

  @Test
  void importingAnAlreadyLoadedEntityCannotOverwriteANewerAdminDecision() throws Exception {
    UUID id = post("Hoạt động sinh viên.", "PRESENT", 1);
    drl.processBatch();
    new org.springframework.transaction.support.TransactionTemplate(transactions)
        .execute(status -> {
          var staleEntity = entityManager.find(vn.sgunotice.entity.AnnouncementEntity.class, id);
          assertThat(staleEntity.getHasDrl()).isFalse();
          drl.review(
              id,
              new DrlService.ReviewInput(
                  true,
                  "Admin kiểm tra quyền lợi trong bài gốc",
                  "a".repeat(64),
                  version(id),
                  false),
              "test-admin");
          staleEntity.touchLastSeen(java.time.Instant.now().plusSeconds(1));
          entityManager.flush();
          return null;
        });
    assertThat(get("/api/v1/announcements?drlOnly=true").path("items").size()).isEqualTo(1);
    assertThat(drl.processBatch()).isZero();
  }

  @Test
  void adminReviewRequiresAuthenticationCsrfAndCurrentVersion() throws Exception {
    UUID id = post("Được cộng ĐRL.", "PRESENT", 1);
    assertThat(request("GET", "/api/admin/drl", null, null, null).statusCode()).isEqualTo(401);
    assertThat(request("POST", "/api/admin/drl/process", null, null, null).statusCode())
        .isEqualTo(403);
    String csrf = get("/api/admin/auth/csrf").path("token").asString();
    assertThat(
            request(
                    "POST",
                    "/api/admin/auth/login",
                    csrf,
                    "username=drl-test-admin&password=" + PASSWORD,
                    "application/x-www-form-urlencoded")
                .statusCode())
        .isEqualTo(200);
    csrf = get("/api/admin/auth/csrf").path("token").asString();
    assertThat(request("POST", "/api/admin/drl/process", csrf, null, null).statusCode())
        .isEqualTo(200);
    String body =
        json.writeValueAsString(
            new DrlService.ReviewInput(
                false,
                "Đã kiểm tra đây là thông báo chấm điểm",
                "a".repeat(64),
                version(id),
                false));
    assertThat(request("PUT", "/api/admin/drl/" + id, null, body, "application/json").statusCode())
        .isEqualTo(403);
    assertThat(request("PUT", "/api/admin/drl/" + id, csrf, body, "application/json").statusCode())
        .isEqualTo(200);
    assertThat(request("PUT", "/api/admin/drl/" + id, csrf, body, "application/json").statusCode())
        .isEqualTo(409);
    assertThat(get("/api/v1/announcements?drlOnly=true").path("items").size()).isZero();
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM admin_audit_events WHERE action='REVIEW_DRL'", Integer.class))
        .isEqualTo(1);
  }
}
