package vn.sgunotice;

import static org.assertj.core.api.Assertions.*;

import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.*;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("data")
@org.springframework.context.annotation.Import(SyncTestConfiguration.class)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class AdminSecurityIT {
  // Deliberately public test-only credential, never the real admin bootstrap password.
  static final String PASSWORD = "Test-only-password-not-for-deployment";
  static final String HASH =
      PasswordEncoderFactories.createDelegatingPasswordEncoder().encode(PASSWORD);

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry r) {
    r.add("app.admin.enabled", () -> "true");
    r.add("app.admin.username", () -> "test-admin");
    r.add("app.admin.password-hash", () -> HASH);
    r.add("server.servlet.session.cookie.secure", () -> "false");
    r.add("app.sync.spool-dir", () -> "/tmp/m05-admin-it-spool");
  }

  @Autowired Environment env;
  @Autowired JsonMapper json;
  @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
  @Autowired SyncTestConfiguration.FakeGateway fake;
  HttpClient client;
  CookieManager cookies;

  @BeforeEach
  void setup() {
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

  HttpResponse<String> req(String method, String path, String token, String form) throws Exception {
    var request =
        HttpRequest.newBuilder(
                URI.create(
                    "http://127.0.0.1:" + env.getRequiredProperty("local.server.port") + path))
            .timeout(Duration.ofSeconds(15));
    if (token != null) request.header("X-CSRF-TOKEN", token);
    if (form != null) request.header("Content-Type", "application/x-www-form-urlencoded");
    return client.send(
        request
            .method(
                method,
                form == null
                    ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(form))
            .build(),
        HttpResponse.BodyHandlers.ofString());
  }

  String csrf() throws Exception {
    var r = req("GET", "/api/admin/auth/csrf", null, null);
    assertThat(r.statusCode()).isEqualTo(200);
    return json.readTree(r.body()).path("token").asString();
  }

  HttpResponse<String> login(String token, String password) throws Exception {
    return req(
        "POST",
        "/api/admin/auth/login",
        token,
        "username=test-admin&password=" + URLEncoder.encode(password, StandardCharsets.UTF_8));
  }

  String sessionId() {
    return cookies.getCookieStore().getCookies().stream()
        .filter(c -> c.getName().equals("JSESSIONID"))
        .findFirst()
        .orElseThrow()
        .getValue();
  }

  @Test
  @Order(1)
  void publicReadsStayAnonymousAndPublicWritesStay405() throws Exception {
    assertThat(req("GET", "/api/v1/faculties", null, null).statusCode()).isEqualTo(200);
    assertThat(req("POST", "/api/v1/faculties", null, null).statusCode()).isEqualTo(405);
    var privateRead = req("GET", "/api/admin/sources", null, null);
    assertThat(privateRead.statusCode()).isEqualTo(401);
    assertThat(privateRead.body()).contains("AUTH_REQUIRED").doesNotContain(HASH, PASSWORD);
  }

  @Test
  @Order(2)
  void adminWritesNeedCsrfAndAuthentication() throws Exception {
    assertThat(req("POST", "/api/admin/faculties", null, null).statusCode()).isEqualTo(403);
    assertThat(req("POST", "/api/admin/faculties", csrf(), null).statusCode()).isEqualTo(401);
  }

  @Test
  @Order(3)
  void loginFailureDoesNotExposeCredentialsAndSuccessRotatesSession() throws Exception {
    String csrf = csrf(), before = sessionId();
    var failed = login(csrf, "wrong-test-password");
    assertThat(failed.statusCode()).isEqualTo(401);
    assertThat(failed.body())
        .contains("AUTH_FAILED")
        .doesNotContain(PASSWORD, HASH, "wrong-test-password");
    var good = login(csrf(), PASSWORD);
    assertThat(good.statusCode()).isEqualTo(200);
    assertThat(sessionId()).isNotEqualTo(before);
    assertThat(good.headers().allValues("Set-Cookie").toString())
        .containsIgnoringCase("HttpOnly")
        .containsIgnoringCase("SameSite=Strict");
    var session = json.readTree(req("GET", "/api/admin/auth/session", null, null).body());
    assertThat(session.path("authenticated").asBoolean()).isTrue();
    assertThat(session.path("username").asString()).isEqualTo("test-admin");
  }

  @Test
  @Order(4)
  void logoutRequiresNewCsrfAfterLoginAndInvalidatesSession() throws Exception {
    String old = csrf();
    assertThat(login(old, PASSWORD).statusCode()).isEqualTo(200);
    assertThat(req("POST", "/api/admin/auth/logout", old, null).statusCode()).isEqualTo(403);
    assertThat(req("POST", "/api/admin/auth/logout", csrf(), null).statusCode()).isEqualTo(204);
    JsonNode session = json.readTree(req("GET", "/api/admin/auth/session", null, null).body());
    assertThat(session.path("authenticated").asBoolean()).isFalse();
  }

  @Test
  @Order(5)
  void authenticatedCatalogCrudAndSyncAreScopedAndKeepPublicWritesClosed() throws Exception {
    jdbc.execute(
        "TRUNCATE processed_sync_batches,sync_cycle_posts,admin_audit_events,notification_outbox,notification_policies,source_checkpoints,crawl_runs,announcement_revisions,announcements,source_faculties,sources,faculties CASCADE");
    assertThat(login(csrf(), PASSWORD).statusCode()).isEqualTo(200);
    String facultyBody = "{\"key\":\"http-faculty\",\"name\":\"HTTP Faculty\"}";
    var faculty = jsonReq("POST", "/api/admin/faculties", facultyBody, true);
    assertThat(faculty.statusCode()).isEqualTo(200);
    String facultyId = json.readTree(faculty.body()).path("id").asString();
    assertThat(
            json.readTree(jsonReq("POST", "/api/admin/faculties", facultyBody, true).body())
                .path("id")
                .asString())
        .isEqualTo(facultyId);
    String input =
        "{\"name\":\"Faculty Page\",\"kind\":\"FACEBOOK_PAGE\",\"url\":\"https://www.facebook.com/HttpFaculty\",\"universityWide\":false,\"facultyIds\":[\""
            + facultyId
            + "\"]}";
    var created = jsonReq("POST", "/api/admin/sources", input, true);
    assertThat(created.statusCode()).as(created.body()).isEqualTo(200);
    var node = json.readTree(created.body());
    String id = node.path("id").asString();
    assertThat(node.path("enabled").asBoolean()).isFalse();
    var noCsrf =
        jsonReq(
            "PUT",
            "/api/admin/sources/" + id + "/enabled",
            "{\"enabled\":true,\"version\":1}",
            false);
    assertThat(noCsrf.statusCode()).isEqualTo(403);
    assertThat(
            jsonReq(
                    "PUT",
                    "/api/admin/sources/" + id + "/enabled",
                    "{\"enabled\":true,\"version\":1}",
                    true)
                .statusCode())
        .isEqualTo(200);
    assertThat(
            jsonReq(
                    "PUT",
                    "/api/admin/sources/" + id + "/enabled",
                    "{\"enabled\":false,\"version\":1}",
                    true)
                .statusCode())
        .isEqualTo(409);
    String malicious =
        input.replace("https://www.facebook.com/HttpFaculty", "https://127.0.0.1/private");
    var rejected = jsonReq("POST", "/api/admin/sources/preview", malicious, true);
    assertThat(rejected.statusCode()).isEqualTo(422);
    assertThat(rejected.body()).doesNotContain("127.0.0.1", "private");
    fake.fetch = c -> fake.page(6, 1, null);
    var sync = req("POST", "/api/admin/sources/" + id + "/sync", csrf(), null);
    assertThat(sync.statusCode()).as(sync.body()).isEqualTo(200);
    assertThat(json.readTree(sync.body()).path("inserted").asInt()).isEqualTo(6);
    var publicFeed = req("GET", "/api/v1/announcements?facultyId=" + facultyId, null, null);
    assertThat(publicFeed.statusCode()).isEqualTo(200);
    assertThat(publicFeed.body())
        .contains("publicationPrecision")
        .doesNotContain("content_text", "password", "resume_cursor", "externalProviderId");
    assertThat(req("GET", "/api/admin/sources/" + id + "/checkpoint", null, null).body())
        .doesNotContain("resume_cursor", "scan_state");
    assertThat(jdbc.queryForObject("SELECT count(*) FROM admin_audit_events", Integer.class))
        .isGreaterThanOrEqualTo(3);
    assertThat(jdbc.queryForObject("SELECT count(*) FROM notification_outbox", Integer.class))
        .isZero();

    // Faculty linked to a source cannot be deleted (409 FACULTY_IN_USE).
    var facultyInUse = req("DELETE", "/api/admin/faculties/" + facultyId, csrf(), null);
    assertThat(facultyInUse.statusCode()).isEqualTo(409);
    assertThat(facultyInUse.body()).contains("FACULTY_IN_USE");

    // Delete source requires CSRF and matching version, cascades all child rows, and clears cache.
    assertThat(req("DELETE", "/api/admin/sources/" + id + "?version=2", null, null).statusCode())
        .isEqualTo(403);
    assertThat(req("DELETE", "/api/admin/sources/" + id + "?version=1", csrf(), null).statusCode())
        .isEqualTo(409);
    assertThat(req("DELETE", "/api/admin/sources/" + id + "?version=2", csrf(), null).statusCode())
        .isEqualTo(204);
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM sources WHERE id=?", Integer.class, UUID.fromString(id)))
        .isZero();
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM announcements WHERE source_id=?",
                Integer.class,
                UUID.fromString(id)))
        .isZero();
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM admin_audit_events WHERE action='DELETE_SOURCE' AND resource_id=?",
                Integer.class,
                UUID.fromString(id)))
        .isEqualTo(1);
    var feedAfterDelete = req("GET", "/api/v1/announcements?facultyId=" + facultyId, null, null);
    assertThat(feedAfterDelete.statusCode()).isEqualTo(200);
    assertThat(json.readTree(feedAfterDelete.body()).path("items")).isEmpty();

    // Once no source references the faculty, deleting it succeeds (204) and records audit.
    assertThat(req("DELETE", "/api/admin/faculties/" + facultyId, null, null).statusCode())
        .isEqualTo(403);
    assertThat(req("DELETE", "/api/admin/faculties/" + facultyId, csrf(), null).statusCode())
        .isEqualTo(204);
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM faculties WHERE id=?",
                Integer.class,
                UUID.fromString(facultyId)))
        .isZero();
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM admin_audit_events WHERE action='DELETE_FACULTY' AND resource_id=?",
                Integer.class,
                UUID.fromString(facultyId)))
        .isEqualTo(1);
  }

  HttpResponse<String> jsonReq(String method, String path, String body, boolean withCsrf)
      throws Exception {
    var r =
        HttpRequest.newBuilder(
                URI.create(
                    "http://127.0.0.1:" + env.getRequiredProperty("local.server.port") + path))
            .timeout(Duration.ofSeconds(15))
            .header("Content-Type", "application/json");
    if (withCsrf) r.header("X-CSRF-TOKEN", csrf());
    return client.send(
        r.method(method, HttpRequest.BodyPublishers.ofString(body)).build(),
        HttpResponse.BodyHandlers.ofString());
  }

  @Test
  @Order(99)
  void repeatedInvalidLoginIsBoundedWithoutTrustingForwardedIp() throws Exception {
    for (int i = 0; i < 5; i++)
      assertThat(login(csrf(), "wrong-test-password").statusCode()).isEqualTo(401);
    var limited = login(csrf(), "wrong-test-password");
    assertThat(limited.statusCode()).isEqualTo(429);
    assertThat(limited.body()).contains("LOGIN_RATE_LIMITED");
  }

  @Test
  @Order(6)
  void legacyPageCanBePreviewedAndValidatedBeforeAudienceWhileSaveAndEnableStayGuarded()
      throws Exception {
    assertThat(login(csrf(), PASSWORD).statusCode()).isEqualTo(200);
    UUID id = UUID.randomUUID();
    jdbc.update(
        "INSERT INTO sources(id,source_key,name,kind,url) VALUES(?,?,?,'FACEBOOK_PAGE',?)",
        id,
        "legacy-http",
        "Imported legacy Page",
        "https://www.facebook.com/LegacyHttpPage");
    String input =
        "{\"name\":\"Imported legacy Page\",\"kind\":\"FACEBOOK_PAGE\",\"url\":\"https://www.facebook.com/LegacyHttpPage\",\"universityWide\":false,\"facultyIds\":[]}";
    assertThat(jsonReq("POST", "/api/admin/sources/preview", input, true).statusCode())
        .isEqualTo(200);
    var invalidSave = jsonReq("POST", "/api/admin/sources", input, true);
    assertThat(invalidSave.statusCode()).isEqualTo(400);
    assertThat(invalidSave.body()).contains("INVALID_SOURCE_AUDIENCE");
    var validation = req("POST", "/api/admin/sources/" + id + "/validate", csrf(), null);
    assertThat(validation.statusCode()).as(validation.body()).isEqualTo(200);
    var enabled =
        jsonReq(
            "PUT",
            "/api/admin/sources/" + id + "/enabled",
            "{\"enabled\":true,\"version\":2}",
            true);
    assertThat(enabled.statusCode()).isEqualTo(409);
    assertThat(enabled.body()).contains("SOURCE_WITHOUT_AUDIENCE");
    String scoped =
        "{\"source\":"
            + input.replace("\"universityWide\":false", "\"universityWide\":true")
            + ",\"version\":2}";
    assertThat(jsonReq("PUT", "/api/admin/sources/" + id, scoped, true).statusCode())
        .isEqualTo(200);
    assertThat(
            jsonReq(
                    "PUT",
                    "/api/admin/sources/" + id + "/enabled",
                    "{\"enabled\":true,\"version\":3}",
                    true)
                .statusCode())
        .isEqualTo(200);
  }
}
