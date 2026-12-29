package vn.sgunotice.crawler.cli;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import tools.jackson.databind.json.JsonMapper;
import vn.sgunotice.crawler.facebook.FacebookAdapter;
import vn.sgunotice.crawler.model.*;
import vn.sgunotice.crawler.spi.*;
import vn.sgunotice.crawler.transport.SafeHttpTransport;
import vn.sgunotice.crawler.website.SguWebsiteAdapter;

/** Explicit opt-in sample command. Never starts Spring, writes a DB or sends notifications. */
public final class CollectSample {
  private CollectSample() {}

  private record Site(String key, SourceKind kind, URI url, String externalId) {
    Site(String key, SourceKind kind, URI url) {
      this(key, kind, url, null);
    }
  }

  private static final List<Site> SITES =
      List.of(
          new Site(
              "TruongDaihocSaiGon.SGU",
              SourceKind.FACEBOOK_PAGE,
              URI.create("https://www.facebook.com/TruongDaihocSaiGon.SGU"),
              "100068228343950"),
          new Site(
              "TuoitrekhoaCongngheThongtinSGU",
              SourceKind.FACEBOOK_PAGE,
              URI.create("https://www.facebook.com/TuoitrekhoaCongngheThongtinSGU"),
              "100057106853723"),
          new Site("sgu-fit", SourceKind.WEBSITE, URI.create("https://fit.sgu.edu.vn/site/")),
          new Site("sgu-ctsv", SourceKind.WEBSITE, URI.create("https://ctsv.sgu.edu.vn/")));

  public static void main(String[] args) {
    String selected = "all";
    int limit = 5;
    for (int i = 0; i < args.length; i += 2) {
      if (i + 1 >= args.length)
        throw new IllegalArgumentException("Expected --source or --limit and value");
      switch (args[i]) {
        case "--source" -> selected = args[i + 1];
        case "--limit" -> limit = Integer.parseInt(args[i + 1]);
        default -> throw new IllegalArgumentException("Unknown option");
      }
    }
    if (limit < 5 || limit > 10) throw new IllegalArgumentException("Sample limit must be 5..10");
    if (!selected.equals("all") && SITES.stream().map(Site::key).noneMatch(selected::equals))
      throw new IllegalArgumentException("Unknown source");
    List<Map<String, Object>> results = new ArrayList<>();
    for (Site site : SITES)
      if (selected.equals("all") || selected.equals(site.key())) results.add(collect(site, limit));
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("schemaVersion", 1);
    result.put("fetchedAt", Instant.now().toString());
    result.put(
        "purpose", "Bounded M04 adapter sample; not a completeness or production certificate");
    result.put("sources", results);
    System.out.println(
        JsonMapper.builder().build().writerWithDefaultPrettyPrinter().writeValueAsString(result));
  }

  private static Map<String, Object> collect(Site site, int limit) {
    Map<String, SourcePost> posts = new LinkedHashMap<>();
    Set<String> warnings = new LinkedHashSet<>(), cursors = new HashSet<>();
    String cursor = null, error = null;
    SourcePage.Boundary boundary = SourcePage.Boundary.UNKNOWN;
    int batches = 0, requests;
    try (SafeHttpTransport http = new SafeHttpTransport(8)) {
      SourceAdapter adapter =
          site.kind() == SourceKind.FACEBOOK_PAGE
              ? new FacebookAdapter(http, Clock.systemUTC(), "28591463417151325")
              : new SguWebsiteAdapter(http, Clock.systemUTC());
      try {
        do {
          SourcePage page =
              adapter.fetch(
                  new SourceRequest(
                      UUID.nameUUIDFromBytes(site.key().getBytes(StandardCharsets.UTF_8)),
                      site.kind(),
                      site.url(),
                      cursor,
                      5,
                      site.externalId()));
          batches++;
          warnings.addAll(page.warningCodes());
          for (SourcePost post : page.posts())
            posts.merge(post.externalId(), post, CollectSample::better);
          cursor = page.nextCursor();
          boundary = page.boundary();
          if (cursor != null && !cursors.add(cursor)) {
            warnings.add("CURSOR_REPEATED");
            boundary = SourcePage.Boundary.UNKNOWN;
            break;
          }
          if (boundary == SourcePage.Boundary.UNKNOWN) break;
        } while (posts.size() < limit && cursor != null && batches < 4);
      } catch (SourceAccessException e) {
        error = e.code().name();
        boundary = SourcePage.Boundary.UNKNOWN;
      }
      requests = http.requestCount();
    }
    List<SourcePost> ordered = new ArrayList<>(posts.values());
    ordered.sort(
        Comparator.comparing(
                (SourcePost p) -> p.publishedAt() == null ? p.observedAt() : p.publishedAt())
            .reversed()
            .thenComparing(SourcePost::externalId));
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("sourceKey", site.key());
    out.put("kind", site.kind().name());
    out.put("url", site.url().toString());
    out.put(
        "status",
        error != null
            ? (ordered.isEmpty() ? "FAILED" : "PARTIAL")
            : warnings.isEmpty() ? "READ" : "WARNING");
    out.put("errorCode", error);
    out.put("requestCount", requests);
    out.put("batchCount", batches);
    out.put("boundary", boundary.name());
    out.put("hasContinuation", cursor != null);
    out.put("warningCodes", warnings);
    out.put("collectedCount", ordered.size());
    out.put("previewLimit", limit);
    out.put("previewIds", ordered.stream().limit(limit).map(SourcePost::externalId).toList());
    out.put("posts", ordered.stream().map(CollectSample::view).toList());
    return out;
  }

  private static SourcePost better(SourcePost a, SourcePost b) {
    if (a.contentState() == ContentState.PRESENT && b.contentState() != ContentState.PRESENT)
      return a;
    if (b.contentState() == ContentState.PRESENT && a.contentState() != ContentState.PRESENT)
      return b;
    return b.content().length() > a.content().length() ? b : a;
  }

  private static Map<String, Object> view(SourcePost post) {
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("externalId", post.externalId());
    out.put("originalUrl", post.originalUrl().toString());
    out.put("title", post.title());
    out.put("content", post.content());
    out.put("contentState", post.contentState().name());
    out.put("publishedAt", post.publishedAt() == null ? null : post.publishedAt().toString());
    out.put("observedAt", post.observedAt().toString());
    out.put("publicationPrecision", post.publicationPrecision().name());
    out.put(
        "media",
        post.media().stream()
            .map(m -> Map.of("url", m.url().toString(), "kind", m.kind().name()))
            .toList());
    return out;
  }
}
