package vn.sgunotice;

import static org.assertj.core.api.Assertions.*;

import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("data")
class FacultyReadApiIT {
  @Autowired JdbcTemplate jdbc;
  @Autowired Environment env;
  @Autowired JsonMapper json;
  UUID a, b, common, onlyA, onlyB, shared;

  @BeforeEach
  void setup() {
    jdbc.execute(
        "TRUNCATE processed_sync_batches, sync_cycle_posts, admin_audit_events, notification_outbox,notification_policies,source_checkpoints,crawl_runs,announcement_revisions,announcements,source_faculties,sources,faculties CASCADE");
    a = UUID.randomUUID();
    b = UUID.randomUUID();
    common = UUID.randomUUID();
    onlyA = UUID.randomUUID();
    onlyB = UUID.randomUUID();
    shared = UUID.randomUUID();
  }

  void faculty(UUID id, String name) {
    jdbc.update(
        "INSERT INTO faculties(id,faculty_key,name) VALUES(?,?,?)", id, id.toString(), name);
  }

  void source(UUID id, boolean global, UUID... faculties) {
    jdbc.update(
        "INSERT INTO sources(id,source_key,name,kind,url,university_wide) VALUES(?,?,?,'FACEBOOK_PAGE','https://example.invalid/page',?)",
        id,
        id.toString(),
        id.toString(),
        global);
    for (UUID faculty : faculties)
      jdbc.update("INSERT INTO source_faculties(source_id,faculty_id) VALUES(?,?)", id, faculty);
  }

  void post(UUID source, int age, boolean hidden) {
    UUID id = UUID.randomUUID();
    jdbc.update(
        """
        INSERT INTO announcements(id,source_id,external_id,canonical_url,content_text,content_state,content_hash,published_at,publication_precision,first_seen_at,last_seen_at,hidden_at)
        VALUES(?,?,?,'https://example.invalid/post','Text','PRESENT',?,now() - (? * interval '1 second'),'SECOND',now() - interval '2 hours',now(),CASE WHEN ? THEN now() ELSE NULL END)
        """,
        id,
        source,
        id.toString(),
        "a".repeat(64),
        age,
        hidden);
  }

  void seed() {
    faculty(a, "Khoa A");
    faculty(b, "Khoa B");
    source(common, true, a);
    source(onlyA, false, a);
    source(onlyB, false, b);
    source(shared, false, a, b);
    post(common, 100, false);
    post(onlyA, 200, false);
    post(onlyB, 50, false);
    post(shared, 300, false);
    post(onlyA, 10, true);
  }

  HttpResponse<String> send(String method, String path) throws Exception {
    try (var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()) {
      return client.send(
          HttpRequest.newBuilder(
                  URI.create(
                      "http://127.0.0.1:" + env.getRequiredProperty("local.server.port") + path))
              .timeout(Duration.ofSeconds(10))
              .method(method, HttpRequest.BodyPublishers.noBody())
              .build(),
          HttpResponse.BodyHandlers.ofString());
    }
  }

  JsonNode get(String path, int status) throws Exception {
    var response = send("GET", path);
    assertThat(response.statusCode()).as(path + " " + response.body()).isEqualTo(status);
    return json.readTree(response.body());
  }

  @Test
  void emptyCatalogDoesNotInventFaculties() throws Exception {
    assertThat(get("/api/v1/faculties", 200).isEmpty()).isTrue();
  }

  @Test
  void catalogExposesOnlyPublicIdentityInStableOrder() throws Exception {
    faculty(b, "Khoa B");
    faculty(a, "Khoa A");
    var rows = get("/api/v1/faculties", 200);
    assertThat(rows.size()).isEqualTo(2);
    assertThat(rows.get(0).path("id").asString()).isEqualTo(a.toString());
    assertThat(rows.get(0).propertyNames()).containsExactlyInAnyOrder("id", "key", "name");
  }

  @Test
  void facultyFeedIncludesCommonAndLinkedSourcesOnceAndPaginates() throws Exception {
    seed();
    List<String> ids = new ArrayList<>(), sources = new ArrayList<>();
    String cursor = null;
    for (int i = 0; i < 4; i++) {
      var page =
          get(
              "/api/v1/announcements?limit=2&facultyId="
                  + a
                  + (cursor == null
                      ? ""
                      : "&cursor=" + URLEncoder.encode(cursor, StandardCharsets.UTF_8)),
              200);
      for (var p : page.path("items")) {
        ids.add(p.path("id").asString());
        sources.add(p.path("sourceId").asString());
      }
      cursor = page.path("nextCursor").isNull() ? null : page.path("nextCursor").asString();
      if (cursor == null) break;
    }
    assertThat(cursor).isNull();
    assertThat(ids).hasSize(3).doesNotHaveDuplicates();
    assertThat(sources).containsExactly(common.toString(), onlyA.toString(), shared.toString());
  }

  @Test
  void sourceStatusUsesSameFacultyScopeAndSharedSourceIsNotDuplicated() throws Exception {
    seed();
    Set<String> ids = new HashSet<>();
    var rows = get("/api/v1/sources?facultyId=" + a, 200);
    for (var p : rows) ids.add(p.path("id").asString());
    assertThat(rows.size()).isEqualTo(3);
    assertThat(ids)
        .containsExactlyInAnyOrder(common.toString(), onlyA.toString(), shared.toString());
  }

  @Test
  void optionalSourceFilterIntersectsFacultyScope() throws Exception {
    seed();
    var same = get("/api/v1/announcements?facultyId=" + a + "&sourceId=" + onlyA, 200);
    assertThat(same.path("items").size()).isEqualTo(1);
    assertThat(
            get("/api/v1/announcements?facultyId=" + a + "&sourceId=" + onlyB, 200)
                .path("items")
                .isEmpty())
        .isTrue();
    assertThat(get("/api/v1/announcements", 200).path("items").size()).isEqualTo(4);
  }

  @Test
  void cursorIsBoundToBothFacultyAndSourceFilters() throws Exception {
    seed();
    String cursor =
        get("/api/v1/announcements?limit=1&facultyId=" + a, 200).path("nextCursor").asString();
    String query = "&cursor=" + URLEncoder.encode(cursor, StandardCharsets.UTF_8);
    assertThat(get("/api/v1/announcements?facultyId=" + b + query, 400).path("code").asString())
        .isEqualTo("INVALID_CURSOR");
    get("/api/v1/announcements?limit=1" + query, 400);
    get("/api/v1/announcements?facultyId=" + a + "&sourceId=" + common + query, 400);
    get("/api/v1/announcements?facultyId=" + a + query, 200);
  }

  @Test
  void invalidAndUnknownFacultyAreExplicitErrors() throws Exception {
    for (String route : List.of("/api/v1/announcements", "/api/v1/sources")) {
      assertThat(get(route + "?facultyId=bad", 400).path("code").asString())
          .isEqualTo("INVALID_FACULTY_ID");
      assertThat(get(route + "?facultyId=", 400).path("code").asString())
          .isEqualTo("INVALID_FACULTY_ID");
      assertThat(get(route + "?facultyId=" + a, 404).path("code").asString())
          .isEqualTo("FACULTY_NOT_FOUND");
    }
  }

  @Test
  void multiFacultySelectionAndCommonOnlyFilterWorkAndBindCursor() throws Exception {
    seed();
    // commonOnly=true returns ONLY university-wide sources (common), excluding onlyA/onlyB/shared.
    var commonOnlyFeed = get("/api/v1/announcements?commonOnly=true", 200);
    assertThat(commonOnlyFeed.path("items").size()).isEqualTo(1);
    assertThat(commonOnlyFeed.path("items").get(0).path("sourceId").asString())
        .isEqualTo(common.toString());
    var commonOnlySources = get("/api/v1/sources?commonOnly=true", 200);
    assertThat(commonOnlySources.size()).isEqualTo(1);
    assertThat(commonOnlySources.get(0).path("id").asString()).isEqualTo(common.toString());

    // facultyIds=a,b returns common + onlyA + onlyB + shared without duplicates and paginates.
    List<String> seenIds = new ArrayList<>();
    String cursor = null;
    for (int i = 0; i < 4; i++) {
      var page =
          get(
              "/api/v1/announcements?limit=2&facultyIds="
                  + b
                  + ","
                  + a
                  + (cursor == null
                      ? ""
                      : "&cursor=" + URLEncoder.encode(cursor, StandardCharsets.UTF_8)),
              200);
      for (var item : page.path("items")) seenIds.add(item.path("id").asString());
      cursor = page.path("nextCursor").isNull() ? null : page.path("nextCursor").asString();
      if (cursor == null) break;
    }
    assertThat(seenIds).hasSize(4).doesNotHaveDuplicates();
    assertThat(get("/api/v1/sources?facultyIds=" + a + "," + b, 200).size()).isEqualTo(4);

    // Cursor from facultyIds=a,b must be rejected when replayed against single faculty or
    // commonOnly.
    String multiCursor =
        get("/api/v1/announcements?limit=1&facultyIds=" + a + "," + b, 200)
            .path("nextCursor")
            .asString();
    String enc = "&cursor=" + URLEncoder.encode(multiCursor, StandardCharsets.UTF_8);
    assertThat(get("/api/v1/announcements?facultyId=" + a + enc, 400).path("code").asString())
        .isEqualTo("INVALID_CURSOR");
    assertThat(get("/api/v1/announcements?commonOnly=true" + enc, 400).path("code").asString())
        .isEqualTo("INVALID_CURSOR");
    // Same set in reverse order matches canonicalized cursor.
    get("/api/v1/announcements?facultyIds=" + b + "," + a + enc, 200);

    // Conflicting filter combinations return 400.
    assertThat(
            get("/api/v1/announcements?commonOnly=true&facultyId=" + a, 400)
                .path("code")
                .asString())
        .isEqualTo("CONFLICTING_FACULTY_FILTER");
    assertThat(
            get("/api/v1/announcements?facultyId=" + a + "&facultyIds=" + b, 400)
                .path("code")
                .asString())
        .isEqualTo("CONFLICTING_FACULTY_FILTER");
    assertThat(get("/api/v1/announcements?commonOnly=maybe", 400).path("code").asString())
        .isEqualTo("INVALID_COMMON_ONLY");
    assertThat(get("/api/v1/announcements?facultyIds=", 400).path("code").asString())
        .isEqualTo("INVALID_FACULTY_ID");
  }

  @Test
  void includeCommonFalseExcludesUniversityWideSourcesAndBindsCursor() throws Exception {
    seed();
    // facultyIds=b&includeCommon=false must return ONLY onlyB + shared, excluding common.
    List<String> sourceIds = new ArrayList<>();
    String cursor = null;
    for (int i = 0; i < 4; i++) {
      var page =
          get(
              "/api/v1/announcements?limit=1&facultyIds="
                  + b
                  + "&includeCommon=false"
                  + (cursor == null
                      ? ""
                      : "&cursor=" + URLEncoder.encode(cursor, StandardCharsets.UTF_8)),
              200);
      for (var item : page.path("items")) sourceIds.add(item.path("sourceId").asString());
      cursor = page.path("nextCursor").isNull() ? null : page.path("nextCursor").asString();
      if (cursor == null) break;
    }
    assertThat(sourceIds).containsExactly(onlyB.toString(), shared.toString());

    // Sources endpoint also excludes university-wide sources when includeCommon=false.
    var srcRows = get("/api/v1/sources?facultyIds=" + b + "&includeCommon=false", 200);
    Set<String> srcIds = new HashSet<>();
    for (var r : srcRows) srcIds.add(r.path("id").asString());
    assertThat(srcIds).containsExactlyInAnyOrder(onlyB.toString(), shared.toString());

    // Cursor created with includeCommon=false must be rejected when replayed with
    // includeCommon=true.
    String exclCursor =
        get("/api/v1/announcements?limit=1&facultyIds=" + b + "&includeCommon=false", 200)
            .path("nextCursor")
            .asString();
    String enc = "&cursor=" + URLEncoder.encode(exclCursor, StandardCharsets.UTF_8);
    assertThat(
            get("/api/v1/announcements?facultyIds=" + b + "&includeCommon=true" + enc, 400)
                .path("code")
                .asString())
        .isEqualTo("INVALID_CURSOR");
    get("/api/v1/announcements?facultyIds=" + b + "&includeCommon=false" + enc, 200);

    // Invalid includeCommon combinations return 400.
    assertThat(get("/api/v1/announcements?includeCommon=false", 400).path("code").asString())
        .isEqualTo("CONFLICTING_FACULTY_FILTER");
    assertThat(
            get("/api/v1/announcements?commonOnly=true&includeCommon=false", 400)
                .path("code")
                .asString())
        .isEqualTo("CONFLICTING_FACULTY_FILTER");
    assertThat(
            get("/api/v1/announcements?facultyIds=" + b + "&includeCommon=maybe", 400)
                .path("code")
                .asString())
        .isEqualTo("INVALID_INCLUDE_COMMON");
  }

  @Test
  void publicRoutesProvideNoFacultyOrSourceWriteCapability() throws Exception {
    for (String route : List.of("/api/v1/faculties", "/api/v1/sources"))
      for (String method : List.of("POST", "PUT", "PATCH", "DELETE"))
        assertThat(send(method, route).statusCode()).isEqualTo(405);
    assertThat(jdbc.queryForObject("SELECT count(*) FROM faculties", Integer.class)).isZero();
  }
}
