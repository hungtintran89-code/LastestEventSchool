package vn.sgunotice.crawler.facebook;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.*;
import tools.jackson.databind.json.JsonMapper;
import vn.sgunotice.crawler.model.*;
import vn.sgunotice.crawler.spi.*;
import vn.sgunotice.crawler.transport.*;

/** Anonymous, bounded adapter; upstream warnings remain visible to the caller. */
public final class FacebookAdapter implements SourceAdapter {
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final String QUERY = "ProfileCometTimelineFeedRefetchQuery";
  private final Map<String, String> resolvedIds = new HashMap<>();
  private final HttpTransport http;
  private final Clock clock;
  private final String documentId;
  private final boolean supplementFromPagePlugin;

  public FacebookAdapter(HttpTransport http, Clock clock, String documentId) {
    this(http, clock, documentId, false);
  }

  public FacebookAdapter(
      HttpTransport http, Clock clock, String documentId, boolean supplementFromPagePlugin) {
    if (documentId == null || !documentId.matches("[1-9][0-9]{5,49}"))
      throw new IllegalArgumentException("Invalid document ID");
    this.http = http;
    this.clock = clock;
    this.documentId = documentId;
    this.supplementFromPagePlugin = supplementFromPagePlugin;
  }

  public SourceKind kind() {
    return SourceKind.FACEBOOK_PAGE;
  }

  public SourcePage fetch(SourceRequest request) throws SourceAccessException {
    var address = FacebookPageAddress.parse(request.url());
    if (request.kind() != kind()) throw invalid();
    String pageId = request.externalSourceId();
    if (pageId == null) {
      pageId = resolvedIds.get(address.url().toString());
      if (pageId == null) {
        pageId = resolvePageId(http, address);
        resolvedIds.put(address.url().toString(), pageId);
      }
    }
    String after = null;
    if (request.cursor() != null)
      try {
        if (request.cursor().length() > 8192) throw new IllegalArgumentException();
        var cursor = JSON.readTree(Base64.getUrlDecoder().decode(request.cursor()));
        if (cursor.path("v").asInt() != 1 || !pageId.equals(cursor.path("pageId").asString()))
          throw new IllegalArgumentException();
        after = cursor.path("after").asString();
        if (after == null || after.isBlank() || after.length() > 4096)
          throw new IllegalArgumentException();
      } catch (Exception e) {
        throw invalid();
      }
    URI referer = address.url();
    byte[] payload = payload(pageId, after, request.pageSize(), documentId);
    var response =
        http.request(
            "POST",
            URI.create("https://www.facebook.com/api/graphql/"),
            Map.of(
                "Content-Type",
                "application/x-www-form-urlencoded",
                "Origin",
                "https://www.facebook.com",
                "Referer",
                referer.toString(),
                "X-FB-Friendly-Name",
                QUERY),
            payload);
    SourcePage parsed = FacebookParser.parse(response.text(), pageId, clock.instant());
    List<SourcePost> posts = new ArrayList<>(parsed.posts());
    List<String> warnings = new ArrayList<>(parsed.warningCodes());
    if (supplementFromPagePlugin && after == null) {
      mergePagePluginSupplement(address.url(), posts);
    }
    boolean detailFailed = false;
    int details = 0;
    for (int i = 0; i < posts.size() && details < 2; i++) {
      SourcePost post = posts.get(i);
      if (post.contentState() != ContentState.PARTIAL
          && post.contentState() != ContentState.UNAVAILABLE) continue;
      details++;
      try {
        var detail = http.request("GET", post.originalUrl(), Map.of(), null);
        var embedded = FacebookParser.embedded(detail.text(), pageId, clock.instant());
        var complete =
            embedded.posts().stream()
                .filter(p ->
                    p.externalId().equals(post.externalId())
                        && p.contentState() == ContentState.PRESENT
                        && p.content().length() >= post.content().length())
                .findFirst();
        if (complete.isPresent()) posts.set(i, complete.get());
        else warnings.add("DETAIL_CONTENT_UNAVAILABLE");
      } catch (SourceAccessException e) {
        warnings.add("DETAIL_" + e.code().name());
        detailFailed = true;
        break;
      }
    }
    String cursor =
        parsed.nextCursor() == null
            ? null
            : Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(
                    JSON.writeValueAsBytes(
                        Map.of("v", 1, "pageId", pageId, "after", parsed.nextCursor())));
    return new SourcePage(
        posts,
        cursor,
        detailFailed ? SourcePage.Boundary.UNKNOWN : parsed.boundary(),
        warnings.stream().distinct().toList());
  }

  public static String resolvePageId(HttpTransport http, FacebookPageAddress address)
      throws SourceAccessException {
    var response = http.request("GET", address.url(), Map.of(), null);
    String id = FacebookParser.resolvePageId(response.text(), address.handle());
    if (address.handle().matches("[0-9]+") && !address.handle().equals(id)) throw invalid();
    return id;
  }

  public static byte[] payload(String pageId, String after, int count, String documentId) {
    try (var resource = FacebookAdapter.class.getResourceAsStream("/facebook/variables.json")) {
      if (resource == null) throw new IllegalStateException("Missing reviewed protocol resource");
      var variables = (tools.jackson.databind.node.ObjectNode) JSON.readTree(resource);
      variables.put("id", pageId);
      variables.put("count", count);
      if (after == null) variables.putNull("cursor");
      else variables.put("cursor", after);
      Map<String, String> form = new LinkedHashMap<>();
      form.put("av", "0");
      form.put("__aaid", "0");
      form.put("__user", "0");
      form.put("__a", "1");
      form.put("__comet_req", "15");
      form.put("fb_api_caller_class", "RelayModern");
      form.put("fb_api_req_friendly_name", QUERY);
      form.put("server_timestamps", "true");
      form.put("fb_dtsg", "");
      form.put("doc_id", documentId);
      form.put("variables", JSON.writeValueAsString(variables));
      return form.entrySet().stream()
          .map(e -> encode(e.getKey()) + "=" + encode(e.getValue()))
          .collect(java.util.stream.Collectors.joining("&"))
          .getBytes(StandardCharsets.UTF_8);
    } catch (java.io.IOException e) {
      throw new IllegalStateException("Cannot read protocol resource", e);
    }
  }

  private void mergePagePluginSupplement(URI pageUrl, List<SourcePost> posts) {
    try {
      URI pluginUri =
          URI.create(
              "https://www.facebook.com/plugins/page.php?href="
                  + encode(pageUrl.toString())
                  + "&tabs=timeline&width=500&height=800&small_header=true&adapt_container_width=true&hide_cover=true&show_facepile=false");
      var pluginResp = http.request("GET", pluginUri, Map.of(), null);
      List<SourcePost> pluginPosts =
          FacebookParser.parsePagePlugin(pluginResp.text(), pageUrl, clock.instant());
      if (pluginPosts.isEmpty()) return;

      boolean added = false;
      for (SourcePost candidate : pluginPosts) {
        if (!matchesExisting(posts, candidate)) {
          posts.add(candidate);
          added = true;
        }
      }
      if (added) {
        posts.sort(
            Comparator.comparing(
                SourcePost::publishedAt, Comparator.nullsLast(Comparator.reverseOrder())));
      }
    } catch (SourceAccessException | RuntimeException ignored) {
      // Page plugin is a best-effort supplement; never fail GraphQL collection on plugin issues.
    }
  }

  private static boolean matchesExisting(List<SourcePost> existing, SourcePost candidate) {
    Instant candTime = candidate.publishedAt();
    String candPrefix = normalizedPrefix(candidate.content());
    for (SourcePost p : existing) {
      if (p.externalId().equals(candidate.externalId())) return true;
      if (candTime != null && p.publishedAt() != null) {
        long diff = Math.abs(candTime.getEpochSecond() - p.publishedAt().getEpochSecond());
        if (diff <= 2) return true;
      }
      if (!candPrefix.isEmpty() && candPrefix.equals(normalizedPrefix(p.content()))) {
        if (candTime == null
            || p.publishedAt() == null
            || Math.abs(candTime.getEpochSecond() - p.publishedAt().getEpochSecond()) <= 3600) {
          return true;
        }
      }
    }
    return false;
  }

  private static String normalizedPrefix(String text) {
    if (text == null || text.isBlank()) return "";
    String collapsed = text.replaceAll("(?U)\\s+", " ").strip();
    if (collapsed.length() < 24) return "";
    return collapsed.substring(0, Math.min(80, collapsed.length())).toLowerCase(Locale.ROOT);
  }

  private static String encode(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }

  private static SourceAccessException invalid() {
    return new SourceAccessException(SourceAccessException.Code.INVALID_RESPONSE);
  }
}
