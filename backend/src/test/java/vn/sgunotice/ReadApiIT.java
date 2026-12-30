package vn.sgunotice;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import vn.sgunotice.crawler.model.ContentState;
import vn.sgunotice.crawler.model.SourceKind;
import vn.sgunotice.crawler.model.SourcePost;
import vn.sgunotice.dto.AnnouncementView;
import vn.sgunotice.dto.FeedPage;
import vn.sgunotice.dto.ProblemView;
import vn.sgunotice.dto.PublicConfig;
import vn.sgunotice.dto.SourceView;
import vn.sgunotice.entity.AnnouncementEntity;
import vn.sgunotice.entity.CrawlRunEntity;
import vn.sgunotice.entity.SourceEntity;
import vn.sgunotice.repository.AnnouncementRepository;
import vn.sgunotice.repository.CrawlRunRepository;
import vn.sgunotice.repository.SourceRepository;
import vn.sgunotice.service.ArchiveImportService;
import vn.sgunotice.service.ContentHasher;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("data")
class ReadApiIT {
  @Autowired Environment environment;
  @Autowired JsonMapper mapper;
  @Autowired JdbcTemplate jdbc;
  @Autowired SourceRepository sourceRepository;
  @Autowired AnnouncementRepository announcementRepository;
  @Autowired CrawlRunRepository crawlRunRepository;
  @Autowired ArchiveImportService importService;
  @Autowired vn.sgunotice.service.FacultyReadService facultyReadService;

  @BeforeEach
  void cleanTables() {
    jdbc.execute(
        "TRUNCATE TABLE processed_sync_batches, sync_cycle_posts, admin_audit_events, notification_outbox, notification_policies, source_checkpoints, "
            + "crawl_runs, announcement_revisions, announcements, source_faculties, sources, faculties CASCADE");
  }

  private HttpResponse<String> send(String method, String path) throws Exception {
    String port = environment.getRequiredProperty("local.server.port");
    try (HttpClient client =
        HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()) {
      HttpRequest.Builder req =
          HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
              .timeout(Duration.ofSeconds(10));
      if ("GET".equals(method)) {
        req.GET();
      } else if ("DELETE".equals(method)) {
        req.DELETE();
      } else {
        req.method(method, HttpRequest.BodyPublishers.noBody());
      }
      return client.send(req.build(), HttpResponse.BodyHandlers.ofString());
    }
  }

  private static String enc(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }

  private static void assertBaselineSecurityHeaders(HttpResponse<String> response) {
    assertThat(response.headers().firstValue("X-Content-Type-Options")).contains("nosniff");
    assertThat(response.headers().firstValue("X-Frame-Options")).contains("DENY");
    assertThat(response.headers().firstValue("Referrer-Policy")).contains("no-referrer");
    assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
  }

  private SourceEntity saveSource(String key, String name, SourceKind kind, boolean enabled) {
    SourceEntity entity =
        new SourceEntity(
            UUID.randomUUID(), key, name, kind, URI.create("https://example.invalid/" + key));
    sourceRepository.saveAndFlush(entity);
    if (enabled) {
      jdbc.update("UPDATE sources SET enabled = true WHERE id = ?", entity.getId());
    }
    return sourceRepository.findById(entity.getId()).orElseThrow();
  }

  private AnnouncementEntity savePost(
      UUID sourceId,
      String externalId,
      String title,
      String content,
      ContentState state,
      Instant publishedAt,
      Instant firstSeenAt,
      Instant lastSeenAt) {
    URI url = URI.create("https://example.invalid/posts/" + externalId);
    SourcePost post =
        new SourcePost(externalId, url, title, content, state, publishedAt, lastSeenAt, List.of());
    String hash = ContentHasher.sha256Hex(url, title, state, content, publishedAt, List.of());
    return announcementRepository.saveAndFlush(
        new AnnouncementEntity(UUID.randomUUID(), sourceId, post, hash, firstSeenAt));
  }

  @Test
  void mixedSourceFeedOrdersByDisplayTimeWithFirstSeenFallbackAndExcludesHiddenRows()
      throws Exception {
    Instant now = Instant.now();
    SourceEntity fb = saveSource("fb-src", "Facebook Page", SourceKind.FACEBOOK_PAGE, true);
    SourceEntity web = saveSource("web-src", "Faculty Website", SourceKind.WEBSITE, true);

    AnnouncementEntity oldest =
        savePost(
            fb.getId(),
            "oldest",
            null,
            "Old post bumped last_seen_at only",
            ContentState.PRESENT,
            now.minusSeconds(3600),
            now.minusSeconds(3500),
            now.minusSeconds(10));
    AnnouncementEntity middleWeb =
        savePost(
            web.getId(),
            "middle-web",
            "Website notice title",
            "Body text from website",
            ContentState.PRESENT,
            now.minusSeconds(1800),
            now.minusSeconds(1700),
            now.minusSeconds(1700));
    AnnouncementEntity undatedNewest =
        savePost(
            fb.getId(),
            "undated",
            null,
            "",
            ContentState.NO_CAPTION,
            null,
            now.minusSeconds(600),
            now.minusSeconds(600));
    AnnouncementEntity hiddenPost =
        savePost(
            web.getId(),
            "hidden",
            "Hidden notice",
            "Must never appear publicly",
            ContentState.PRESENT,
            now.minusSeconds(300),
            now.minusSeconds(300),
            now.minusSeconds(300));
    jdbc.update(
        "UPDATE announcements SET hidden_at = ? WHERE id = ?",
        Timestamp.from(now.minusSeconds(100)),
        hiddenPost.getId());

    HttpResponse<String> response = send("GET", "/api/v1/announcements?limit=10");
    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.headers().firstValue("Content-Type").orElse(""))
        .startsWith("application/json");
    assertBaselineSecurityHeaders(response);

    FeedPage page = mapper.readValue(response.body(), FeedPage.class);
    assertThat(page.nextCursor()).isNull();
    assertThat(page.items())
        .extracting(AnnouncementView::id)
        .containsExactly(undatedNewest.getId(), middleWeb.getId(), oldest.getId());

    AnnouncementView first = page.items().get(0);
    assertThat(first.sourceKind()).isEqualTo(SourceKind.FACEBOOK_PAGE);
    assertThat(first.publishedAt()).isNull();
    assertThat(first.dateBasis()).isEqualTo(AnnouncementView.DateBasis.FIRST_SEEN);
    assertThat(first.displayTime()).isEqualTo(first.firstSeenAt());
    assertThat(first.contentState()).isEqualTo(ContentState.NO_CAPTION);
    assertThat(first.excerpt()).isEmpty();
    assertThat(first.label()).isNotBlank();

    AnnouncementView second = page.items().get(1);
    assertThat(second.sourceKind()).isEqualTo(SourceKind.WEBSITE);
    assertThat(second.dateBasis()).isEqualTo(AnnouncementView.DateBasis.PUBLISHED);
    assertThat(second.label()).isEqualTo("Website notice title");

    Map<?, ?> rawMap = mapper.readValue(response.body(), Map.class);
    Map<?, ?> rawItem = (Map<?, ?>) ((List<?>) rawMap.get("items")).getFirst();
    assertThat(rawItem.containsKey("contentText")).isFalse();
    assertThat(rawItem.containsKey("contentHash")).isFalse();
    assertThat(rawItem.containsKey("mediaReferences")).isFalse();
    assertThat(rawItem.containsKey("hiddenAt")).isFalse();
    assertThat(rawItem.containsKey("lastSeenAt")).isFalse();
  }

  @Test
  void keysetPaginationTraversesAll48ImportedPostsWithoutDuplicatesEvenWhenNewPostArrives()
      throws Exception {
    Path archive = resolveRealArchivePath();
    assertThat(archive).exists();
    importService.importFile(archive, false, archive.getParent());

    List<AnnouncementView> collected = new ArrayList<>();
    Set<UUID> seenIds = new LinkedHashSet<>();
    String cursor = null;
    int pages = 0;
    boolean insertedConcurrentPost = false;

    while (true) {
      String path =
          cursor == null
              ? "/api/v1/announcements?limit=10"
              : "/api/v1/announcements?limit=10&cursor=" + enc(cursor);
      HttpResponse<String> response = send("GET", path);
      assertThat(response.statusCode()).isEqualTo(200);
      FeedPage page = mapper.readValue(response.body(), FeedPage.class);
      pages++;
      for (AnnouncementView item : page.items()) {
        assertThat(seenIds.add(item.id())).as("Duplicate item across pages").isTrue();
        assertThat(item.excerpt().codePointCount(0, item.excerpt().length()))
            .isLessThanOrEqualTo(280);
        assertThat(item.label().codePointCount(0, item.label().length())).isLessThanOrEqualTo(160);
        collected.add(item);
      }

      if (!insertedConcurrentPost) {
        // Insert a brand-new post AFTER snapshotAt between page 1 and page 2.
        UUID anySource = sourceRepository.findAllByOrderByNameAscIdAsc().getFirst().getId();
        Instant afterSnapshot = page.snapshotAt().plusSeconds(10);
        savePost(
            anySource,
            "late-arrival",
            "Late arrival post",
            "Should not shift active snapshot pagination",
            ContentState.PRESENT,
            afterSnapshot,
            afterSnapshot,
            afterSnapshot);
        insertedConcurrentPost = true;
      }

      if (page.nextCursor() == null) {
        break;
      }
      cursor = page.nextCursor();
      assertThat(pages).isLessThan(20);
    }

    assertThat(pages).isEqualTo(5);
    assertThat(collected).hasSize(48);
    // Verify global DESC ordering on (displayTime, id)
    for (int i = 1; i < collected.size(); i++) {
      AnnouncementView prev = collected.get(i - 1);
      AnnouncementView curr = collected.get(i);
      int cmp = prev.displayTime().compareTo(curr.displayTime());
      assertThat(cmp >= 0).isTrue();
      if (cmp == 0) {
        assertThat(prev.id().compareTo(curr.id())).isGreaterThan(0);
      }
    }
  }

  @Test
  void sourceFilterScopesResultsAndRejectsCrossSourceCursorReplay() throws Exception {
    Path archive = resolveRealArchivePath();
    importService.importFile(archive, false, archive.getParent());
    List<SourceEntity> sources = sourceRepository.findAllByOrderByNameAscIdAsc();
    UUID sourceA = sources.get(0).getId();
    UUID sourceB = sources.get(1).getId();

    HttpResponse<String> firstPage =
        send("GET", "/api/v1/announcements?limit=5&sourceId=" + sourceA);
    assertThat(firstPage.statusCode()).isEqualTo(200);
    FeedPage pageA = mapper.readValue(firstPage.body(), FeedPage.class);
    assertThat(pageA.items()).hasSize(5);
    assertThat(pageA.items()).allSatisfy(i -> assertThat(i.sourceId()).isEqualTo(sourceA));
    assertThat(pageA.nextCursor()).isNotNull();

    // Replaying sourceA cursor against sourceB or unscoped feed must fail with HTTP 400.
    for (String replayPath :
        List.of(
            "/api/v1/announcements?limit=5&sourceId="
                + sourceB
                + "&cursor="
                + enc(pageA.nextCursor()),
            "/api/v1/announcements?limit=5&cursor=" + enc(pageA.nextCursor()))) {
      HttpResponse<String> replay = send("GET", replayPath);
      assertThat(replay.statusCode()).isEqualTo(400);
      assertThat(replay.headers().firstValue("Content-Type").orElse(""))
          .startsWith("application/problem+json");
      ProblemView problem = mapper.readValue(replay.body(), ProblemView.class);
      assertThat(problem.code()).isEqualTo("INVALID_CURSOR");
    }
  }

  @Test
  void invalidQueryParametersReturnSafeProblemJsonWithSecurityHeaders() throws Exception {
    List<String> badPaths =
        List.of(
            "/api/v1/announcements?limit=0",
            "/api/v1/announcements?limit=-5",
            "/api/v1/announcements?limit=101",
            "/api/v1/announcements?limit=abc",
            "/api/v1/announcements?limit=20;DROP%20TABLE%20announcements",
            "/api/v1/announcements?sourceId=not-a-uuid",
            "/api/v1/announcements?sourceId=1-2-3-4-5",
            "/api/v1/announcements?cursor=",
            "/api/v1/announcements?cursor=forged.cursor",
            "/api/v1/announcements?cursor=" + "a".repeat(2049));

    for (String path : badPaths) {
      HttpResponse<String> resp = send("GET", path);
      assertThat(resp.statusCode()).as("Path %s", path).isEqualTo(400);
      assertThat(resp.headers().firstValue("Content-Type").orElse(""))
          .startsWith("application/problem+json");
      assertBaselineSecurityHeaders(resp);
      ProblemView problem = mapper.readValue(resp.body(), ProblemView.class);
      assertThat(problem.status()).isEqualTo(400);
      assertThat(problem.code()).matches("[A-Z0-9_]{1,64}");
      assertThat(resp.body())
          .doesNotContain("Exception", "java.", "org.springframework", "SELECT ", "Whitelabel");
    }
  }

  @Test
  void sourcesAndPublicConfigExposeOnlySafePublicFields() throws Exception {
    Instant now = Instant.now();
    SourceEntity disabled =
        saveSource("s-disabled", "A Disabled Source", SourceKind.FACEBOOK_PAGE, false);
    SourceEntity freshOk = saveSource("s-ok", "B Fresh OK Source", SourceKind.WEBSITE, true);
    SourceEntity warned = saveSource("s-warn", "C Warning Source", SourceKind.FACEBOOK_PAGE, true);
    SourceEntity failed = saveSource("s-err", "D Error Source", SourceKind.WEBSITE, true);
    SourceEntity never = saveSource("s-never", "E Never Fetched Source", SourceKind.WEBSITE, true);

    freshOk.recordObservation(now.minusSeconds(300), now.minusSeconds(300));
    sourceRepository.saveAndFlush(freshOk);
    crawlRunRepository.saveAndFlush(
        new CrawlRunEntity(
            UUID.randomUUID(),
            freshOk.getId(),
            CrawlRunEntity.Mode.SCHEDULED,
            CrawlRunEntity.Status.SUCCESS,
            now.minusSeconds(310),
            now.minusSeconds(300),
            5,
            1,
            0,
            List.of(),
            null));

    warned.recordObservation(now.minusSeconds(10800), now.minusSeconds(10800));
    sourceRepository.saveAndFlush(warned);
    crawlRunRepository.saveAndFlush(
        new CrawlRunEntity(
            UUID.randomUUID(),
            warned.getId(),
            CrawlRunEntity.Mode.INITIAL_IMPORT,
            CrawlRunEntity.Status.SUCCESS,
            now.minusSeconds(10810),
            now.minusSeconds(10800),
            10,
            10,
            0,
            List.of("PUBLIC_WINDOW_UNVERIFIED", "unsafe raw error with spaces!"),
            null));

    failed.recordObservation(now.minusSeconds(60), null);
    sourceRepository.saveAndFlush(failed);
    crawlRunRepository.saveAndFlush(
        new CrawlRunEntity(
            UUID.randomUUID(),
            failed.getId(),
            CrawlRunEntity.Mode.SCHEDULED,
            CrawlRunEntity.Status.FAILED,
            now.minusSeconds(70),
            now.minusSeconds(60),
            0,
            0,
            0,
            List.of(),
            "UPSTREAM_503"));

    HttpResponse<String> srcResp = send("GET", "/api/v1/sources");
    assertThat(srcResp.statusCode()).isEqualTo(200);
    assertBaselineSecurityHeaders(srcResp);
    assertThat(srcResp.body()).doesNotContain("unsafe raw error", "resumeCursor", "UPSTREAM_503");

    List<SourceView> views = mapper.readValue(srcResp.body(), new TypeReference<>() {});
    assertThat(views).hasSize(5);
    assertThat(views.get(0).id()).isEqualTo(disabled.getId());
    assertThat(views.get(0).status()).isEqualTo(SourceView.Status.DISABLED);
    assertThat(views.get(1).status()).isEqualTo(SourceView.Status.OK);
    assertThat(views.get(1).stale()).isFalse();
    assertThat(views.get(2).status()).isEqualTo(SourceView.Status.WARNING);
    assertThat(views.get(2).stale()).isTrue();
    assertThat(views.get(2).warningCodes()).containsExactly("PUBLIC_WINDOW_UNVERIFIED");
    assertThat(views.get(3).status()).isEqualTo(SourceView.Status.ERROR);
    assertThat(views.get(3).stale()).isTrue();
    assertThat(views.get(4).id()).isEqualTo(never.getId());
    assertThat(views.get(4).status()).isEqualTo(SourceView.Status.NEVER_FETCHED);
    assertThat(views.get(4).stale()).isTrue();

    HttpResponse<String> cfgResp = send("GET", "/api/v1/public-config");
    assertThat(cfgResp.statusCode()).isEqualTo(200);
    assertBaselineSecurityHeaders(cfgResp);
    PublicConfig cfg = mapper.readValue(cfgResp.body(), PublicConfig.class);
    assertThat(cfg.facultyKey()).isEqualTo("sgu-cntt");
    assertThat(cfg.facultyName()).isEqualTo("Công nghệ thông tin");
    assertThat(cfg.telegramEnabled()).isFalse();
    assertThat(cfg.telegramChannelUrl()).isNull();
    assertThat(cfgResp.body()).doesNotContain("token", "secret", "password");
  }

  @Test
  void writeMethodsAndUnknownPathsReturnSafeProblemJson() throws Exception {
    for (String method : List.of("POST", "PUT", "DELETE", "PATCH")) {
      HttpResponse<String> resp = send(method, "/api/v1/announcements");
      assertThat(resp.statusCode()).as("Method %s", method).isEqualTo(405);
      assertThat(resp.headers().firstValue("Content-Type").orElse(""))
          .startsWith("application/problem+json");
      assertBaselineSecurityHeaders(resp);
      ProblemView problem = mapper.readValue(resp.body(), ProblemView.class);
      assertThat(problem.code()).isEqualTo("METHOD_NOT_ALLOWED");
    }

    HttpResponse<String> notFound = send("GET", "/api/v1/does-not-exist");
    assertThat(notFound.statusCode()).isEqualTo(404);
    assertThat(notFound.headers().firstValue("Content-Type").orElse(""))
        .startsWith("application/problem+json");
    assertThat(notFound.body()).doesNotContain("Whitelabel", "<html>");
    ProblemView nf = mapper.readValue(notFound.body(), ProblemView.class);
    assertThat(nf.code()).isEqualTo("NOT_FOUND");
  }

  private static Path resolveRealArchivePath() {
    String envPath = System.getenv("ARCHIVE_FIXTURE_PATH");
    if (envPath != null && !envPath.isBlank()) {
      return Path.of(envPath);
    }
    Path candidate = Path.of("experiments/facebook_archive.json");
    if (Files.isRegularFile(candidate)) {
      return candidate;
    }
    return Path.of("../experiments/facebook_archive.json");
  }

  @Test
  void unsupportedAcceptIsAClientErrorRatherThanAnInternalServerError() throws Exception {
    String port = environment.getRequiredProperty("local.server.port");
    try (var client = HttpClient.newHttpClient()) {
      var response =
          client.send(
              HttpRequest.newBuilder(
                      URI.create("http://127.0.0.1:" + port + "/api/v1/announcements"))
                  .header("Accept", "text/html")
                  .timeout(Duration.ofSeconds(10))
                  .GET()
                  .build(),
              HttpResponse.BodyHandlers.ofString());
      assertThat(response.statusCode()).isEqualTo(406);
      assertThat(response.body()).contains("NOT_ACCEPTABLE").doesNotContain("Exception", "SELECT ");
    }
  }

  @Test
  void archiveImportTimeDoesNotMasqueradeAsSourceFetchSuccess() {
    var source = saveSource("import-only", "Import only", SourceKind.WEBSITE, true);
    Instant now = Instant.now();
    crawlRunRepository.saveAndFlush(
        new CrawlRunEntity(
            UUID.randomUUID(),
            source.getId(),
            CrawlRunEntity.Mode.INITIAL_IMPORT,
            CrawlRunEntity.Status.SUCCESS,
            now,
            now,
            0,
            0,
            0,
            List.of(),
            null));
    var status =
        new vn.sgunotice.service.SourceStatusService(
                sourceRepository,
                crawlRunRepository,
                new vn.sgunotice.config.AppProperties(null, null, null, null),
                java.time.Clock.systemUTC(),
                facultyReadService)
            .listSources()
            .getFirst();
    assertThat(status.lastSuccessAt()).isNull();
    assertThat(status.stale()).isTrue();
    assertThat(status.status()).isEqualTo(SourceView.Status.WARNING);
  }
}
