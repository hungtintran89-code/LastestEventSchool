package vn.sgunotice.crawler.facebook;

import java.net.URI;
import java.text.Normalizer;
import java.time.Instant;
import java.util.*;
import org.jsoup.Jsoup;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.*;
import vn.sgunotice.crawler.model.*;
import vn.sgunotice.crawler.spi.*;

/** Inert JSON/Relay parser ported from the reviewed MIT Python baseline. */
public final class FacebookParser {
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final java.util.regex.Pattern FB_PHOTO_FBID =
      java.util.regex.Pattern.compile("/[0-9]{4,}_([1-9][0-9]{9,22})_[0-9]{4,}_");

  private FacebookParser() {}

  public static List<JsonNode> documents(String raw) throws SourceAccessException {
    if (raw.length() > 5 * 1024 * 1024) throw failure();
    List<JsonNode> docs = new ArrayList<>();
    int index = 0;
    while (index < raw.length()) {
      while (index < raw.length() && Character.isWhitespace(raw.charAt(index))) index++;
      if (index == raw.length()) break;
      if (raw.startsWith("for (;;);", index)) {
        index += 9;
        continue;
      }
      int start = index, depth = 0;
      boolean quoted = false, escaped = false, done = false;
      if (raw.charAt(start) != '{' && raw.charAt(start) != '[') throw failure();
      for (; index < raw.length(); index++) {
        char c = raw.charAt(index);
        if (quoted) {
          if (escaped) escaped = false;
          else if (c == '\\') escaped = true;
          else if (c == '"') quoted = false;
        } else if (c == '"') quoted = true;
        else if (c == '{' || c == '[') {
          if (++depth > 64) throw failure();
        } else if (c == '}' || c == ']') {
          if (--depth == 0) {
            try {
              JsonNode node = JSON.readTree(raw.substring(start, index + 1));
              if (node.isArray())
                for (JsonNode item : node) {
                  if (!item.isObject()) throw failure();
                  docs.add(item);
                }
              else docs.add(node);
            } catch (SourceAccessException e) {
              throw e;
            } catch (Exception e) {
              throw failure();
            }
            index++;
            done = true;
            break;
          }
        }
      }
      if (!done) throw failure();
      if (docs.size() > 512) throw failure();
    }
    if (docs.isEmpty()) throw failure();
    return docs;
  }

  public static SourcePage parse(String raw, String handle, Instant observed)
      throws SourceAccessException {
    List<JsonNode> roots = new ArrayList<>();
    Set<String> warnings = new LinkedHashSet<>();
    ObjectNode info = JSON.createObjectNode();
    for (JsonNode doc : documents(raw)) {
      if (doc.hasNonNull("error")) throw failure();
      if (doc.hasNonNull("errors") && !doc.path("errors").isArray()) throw failure();
      for (JsonNode error : doc.path("errors")) {
        if (!"WARNING".equals(text(error.get("severity")))) throw failure();
        warnings.add("SOURCE_WARNING");
      }
      JsonNode data = doc.get("data");
      if (data == null || !data.isObject()) continue;
      JsonNode path = doc.get("path");
      if (path != null && path.isArray() && !path.isEmpty()) {
        if ("page_info".equals(text(path.get(path.size() - 1)))) info.setAll((ObjectNode) data);
        boolean applied = false;
        for (JsonNode root : roots)
          if (apply(root, path, data)) {
            applied = true;
            break;
          }
        if (!applied) {
          roots.add(data.deepCopy());
          warnings.add("UNAPPLIED_RELAY_FRAGMENT");
        }
      } else roots.add(data.deepCopy());
    }
    List<JsonNode> stories = new ArrayList<>();
    boolean[] connection = {false};
    for (JsonNode root : roots) walk(root, stories, info, connection, 0);
    if (!connection[0] && stories.isEmpty()) throw failure();
    Map<String, SourcePost> posts = new LinkedHashMap<>();
    for (JsonNode story : stories) {
      try {
        SourcePost post = normalize(story, handle, observed, warnings);
        SourcePost old = posts.get(post.externalId());
        if (old == null || quality(post) > quality(old)) posts.put(post.externalId(), post);
      } catch (IllegalArgumentException e) {
        warnings.add("INVALID_STORY_SKIPPED");
      }
    }
    if (!stories.isEmpty() && posts.isEmpty()) throw failure();
    String cursor = text(info.get("end_cursor"));
    if (cursor != null && cursor.isBlank()) cursor = null;
    if (cursor != null && cursor.length() > 4096) {
      cursor = null;
      warnings.add("CURSOR_INVALID");
    }
    SourcePage.Boundary boundary = SourcePage.Boundary.UNKNOWN;
    if (info.path("has_next_page").isBoolean() && !info.path("has_next_page").asBoolean()) {
      boundary = SourcePage.Boundary.END_REPORTED;
      cursor = null;
    } else if (cursor != null) boundary = SourcePage.Boundary.MORE;
    else warnings.add("CURSOR_UNAVAILABLE");
    if (posts.isEmpty() && boundary != SourcePage.Boundary.END_REPORTED)
      warnings.add("EMPTY_UNVERIFIED");
    return new SourcePage(
        new ArrayList<>(posts.values()), cursor, boundary, new ArrayList<>(warnings));
  }

  private static int quality(SourcePost p) {
    return p.content().length() + (p.contentState() == ContentState.PRESENT ? 1_000_000 : 0);
  }

  private static boolean apply(JsonNode root, JsonNode path, JsonNode data) {
    if (path.size() > 64) return false;
    JsonNode parent = root;
    for (int i = 0; i < path.size() - 1; i++) {
      parent = child(parent, path.get(i));
      if (parent == null) return false;
    }
    JsonNode key = path.get(path.size() - 1), old = child(parent, key);
    if (old instanceof ObjectNode object && data instanceof ObjectNode value) {
      object.setAll(value);
      return true;
    }
    if (parent instanceof ObjectNode object && key.isString()) {
      object.set(key.asString(), data.deepCopy());
      return true;
    }
    if (parent instanceof ArrayNode array && key.isIntegralNumber()) {
      int i = key.asInt();
      if (i < 0 || i > array.size()) return false;
      if (i == array.size()) array.add(data.deepCopy());
      else array.set(i, data.deepCopy());
      return true;
    }
    return false;
  }

  private static JsonNode child(JsonNode node, JsonNode key) {
    if (node == null) return null;
    if (node.isObject() && key.isString()) return node.get(key.asString());
    if (node.isArray() && key.isIntegralNumber() && key.asInt() >= 0 && key.asInt() < node.size())
      return node.get(key.asInt());
    return null;
  }

  private static void walk(
      JsonNode node, List<JsonNode> stories, ObjectNode info, boolean[] connection, int depth) {
    if (node == null || depth > 64) return;
    if (node.isObject()) {
      for (String key : List.of("timeline_list_feed_units", "timeline_feed_units")) {
        JsonNode feed = node.get(key);
        if (feed != null && feed.isObject()) {
          connection[0] = true;
          for (JsonNode edge : feed.path("edges"))
            if (edge.path("node").isObject()) stories.add(edge.path("node"));
          if (feed.path("page_info").isObject()) info.setAll((ObjectNode) feed.path("page_info"));
          return;
        }
      }
      if (node.has("post_id") && "Story".equals(text(node.get("__typename")))) {
        stories.add(node);
        return;
      }
      if (node.path("page_info").isObject()) {
        info.setAll((ObjectNode) node.path("page_info"));
        connection[0] = true;
      }
      for (var entry : node.properties())
        if (!Set.of("feedback", "comments", "actors", "attached_story").contains(entry.getKey()))
          walk(entry.getValue(), stories, info, connection, depth + 1);
    } else if (node.isArray())
      for (JsonNode child : node) walk(child, stories, info, connection, depth + 1);
  }

  private static SourcePost normalize(
      JsonNode node, String handle, Instant observed, Set<String> warnings) {
    String id = text(node.get("post_id"));
    if (id == null || !id.matches("[1-9][0-9]{0,49}"))
      throw new IllegalArgumentException("Invalid post ID");
    JsonNode inner = at(node, "comet_sections", "content", "story");
    if (inner == null || !inner.isObject()) inner = node;
    String own = caption(inner);
    if (own.isBlank()) own = caption(node);
    JsonNode shared = inner.get("attached_story");
    if (shared == null)
      shared = at(inner, "comet_sections", "attached_story", "story", "attached_story");
    if (shared == null) shared = node.get("attached_story");
    String sharedText = caption(shared);
    String content = own;
    if (!sharedText.isBlank() && !normalized(own).contains(normalized(sharedText)))
      content = own.isBlank() ? sharedText : own + "\n\n[nội dung bài được chia sẻ]\n" + sharedText;
    boolean partial = truncated(node) || truncated(inner);
    if (content.length() > 200000) {
      content = content.substring(0, 200000);
      partial = true;
    }
    URI url = URI.create("https://www.facebook.com/" + handle + "/posts/" + id);
    // The live endpoint rotates pfbid aliases for the same numeric post_id.
    // A stable numeric post route avoids manufacturing a revision on each poll.
    Set<MediaReference.Kind> kinds = new LinkedHashSet<>();
    media(node.get("attachments"), kinds, 0);
    media(inner.get("attachments"), kinds, 0);
    List<MediaReference> refs = new ArrayList<>();
    for (var kind : kinds) refs.add(new MediaReference(url, kind, null));
    Instant published = null;
    JsonNode timestamp = node.get("creation_time");
    if (timestamp != null && timestamp.isNumber()) {
      long seconds = timestamp.asLong();
      if (seconds >= 1072915200L && seconds <= observed.getEpochSecond() + 86400)
        published = Instant.ofEpochSecond(seconds);
    }
    if (published == null) warnings.add("MISSING_PUBLISHED_AT");
    ContentState state;
    if (!content.isBlank()) state = partial ? ContentState.PARTIAL : ContentState.PRESENT;
    else if (kinds.contains(MediaReference.Kind.IMAGE)) state = ContentState.NO_CAPTION;
    else state = ContentState.UNAVAILABLE;
    if (state == ContentState.PARTIAL) warnings.add("CAPTION_PARTIAL");
    if (state == ContentState.UNAVAILABLE) warnings.add("CAPTION_UNAVAILABLE");
    return new SourcePost(id, url, null, content, state, published, observed, refs);
  }

  private static void media(JsonNode node, Set<MediaReference.Kind> kinds, int depth) {
    if (node == null || depth > 32) return;
    if (node.isObject()) {
      String type = text(node.get("__typename"));
      if (type != null)
        switch (type) {
          case "Photo", "Album" -> kinds.add(MediaReference.Kind.IMAGE);
          case "Video", "Reel" -> kinds.add(MediaReference.Kind.VIDEO);
          case "ExternalUrl" -> kinds.add(MediaReference.Kind.LINK);
          default -> {}
        }
      for (var entry : node.properties())
        if (!Set.of("feedback", "comments", "actors").contains(entry.getKey()))
          media(entry.getValue(), kinds, depth + 1);
    } else if (node.isArray()) for (var child : node) media(child, kinds, depth + 1);
  }

  private static String normalized(String text) {
    return Normalizer.normalize(text, Normalizer.Form.NFC).replaceAll("(?U)\\s+", " ").strip();
  }

  private static String caption(JsonNode node) {
    String best = "";
    for (JsonNode candidate :
        Arrays.asList(
            at(node, "message", "text"),
            at(node, "comet_sections", "message", "story", "message", "text"),
            at(node, "comet_sections", "message_container", "story", "message", "text"))) {
      String text = text(candidate);
      if (text != null && text.strip().length() > best.length()) best = text.strip();
    }
    return best;
  }

  private static boolean truncated(JsonNode node) {
    for (JsonNode value :
        Arrays.asList(
            at(node, "message", "is_truncated"),
            at(node, "message", "truncated"),
            at(node, "comet_sections", "message", "story", "message", "is_truncated")))
      if (value != null && value.isBoolean() && value.asBoolean()) return true;
    return false;
  }

  public static JsonNode at(JsonNode value, String... path) {
    for (String key : path) {
      if (value == null) return null;
      value = value.get(key);
    }
    return value;
  }

  public static String text(JsonNode node) {
    return node == null
        ? null
        : node.isString() ? node.asString() : node.isNumber() ? node.toString() : null;
  }

  /**
   * Inertly extracts the official public Facebook Page Plugin ({@code plugins/page.php}) JSON
   * {@code timelinePosts} array. Returns an empty list if the page has no plugin timeline (e.g.
   * numeric-only New Pages Experience) or unexpected structure; never executes scripts.
   */
  public static List<SourcePost> parsePagePlugin(String html, URI pageUrl, Instant observed) {
    if (html == null || html.isEmpty() || html.length() > 5 * 1024 * 1024 || pageUrl == null) {
      return List.of();
    }
    var doc = Jsoup.parse(html);
    for (var script : doc.select("script")) {
      String data = script.data();
      int marker = data.indexOf("\"timelinePosts\":[");
      if (marker < 0) continue;
      int arrayStart = data.indexOf('[', marker);
      if (arrayStart < 0) continue;
      String slice = extractBalancedJsonArray(data, arrayStart);
      if (slice == null) continue;
      try {
        JsonNode array = JSON.readTree(slice);
        if (!array.isArray()) continue;
        List<SourcePost> results = new ArrayList<>();
        Set<String> seenIds = new HashSet<>();
        for (JsonNode item : array) {
          if (!item.isObject()) continue;
          SourcePost post = normalizePluginPost(item, pageUrl, observed);
          if (post != null && post.publishedAt() != null && seenIds.add(post.externalId())) {
            results.add(post);
          }
        }
        if (!results.isEmpty()) return results;
      } catch (Exception ignored) {
        // Best-effort supplement only; GraphQL remains the primary source.
      }
    }
    return List.of();
  }

  private static String extractBalancedJsonArray(String raw, int start) {
    int depth = 0;
    boolean quoted = false, escaped = false;
    int limit = Math.min(raw.length(), start + 2 * 1024 * 1024);
    for (int i = start; i < limit; i++) {
      char c = raw.charAt(i);
      if (quoted) {
        if (escaped) escaped = false;
        else if (c == '\\') escaped = true;
        else if (c == '"') quoted = false;
      } else if (c == '"') {
        quoted = true;
      } else if (c == '[' || c == '{') {
        if (++depth > 64) return null;
      } else if (c == ']' || c == '}') {
        if (--depth == 0) return raw.substring(start, i + 1);
      }
    }
    return null;
  }

  private static SourcePost normalizePluginPost(JsonNode item, URI pageUrl, Instant observed) {
    JsonNode created = item.get("createdTime");
    if (created == null || !created.isNumber()) return null;
    long seconds = created.asLong();
    if (seconds < 1072915200L || seconds > observed.getEpochSecond() + 86400) return null;
    Instant published = Instant.ofEpochSecond(seconds);

    String own = text(item.get("message"));
    own = own == null ? "" : own.strip();
    String linkTitle = text(item.get("linkTitle"));
    if (own.isBlank() && linkTitle != null && !linkTitle.isBlank()) own = linkTitle.strip();

    JsonNode attached = item.get("attachedStory");
    String shared = attached != null && attached.isObject() ? text(attached.get("message")) : null;
    shared = shared == null ? "" : shared.strip();

    String content = own;
    if (!shared.isBlank() && !normalized(own).contains(normalized(shared))) {
      content = own.isBlank() ? shared : own + "\n\n[nội dung bài được chia sẻ]\n" + shared;
    }
    boolean partial = false;
    if (content.length() > 200000) {
      content = content.substring(0, 200000);
      partial = true;
    }

    URI targetUrl = resolvePluginPostUrl(item, pageUrl);
    Set<MediaReference.Kind> kinds = new LinkedHashSet<>();
    String attType = text(item.get("attachmentType"));
    if (attType != null) {
      switch (attType.toLowerCase(Locale.ROOT)) {
        case "photo", "album" -> kinds.add(MediaReference.Kind.IMAGE);
        case "video", "reel" -> kinds.add(MediaReference.Kind.VIDEO);
        case "link", "share" -> kinds.add(MediaReference.Kind.LINK);
        default -> {}
      }
    }
    if (kinds.isEmpty()
        && (text(item.get("photoURL")) != null || item.path("albumPhotoCount").asInt(0) > 0)) {
      kinds.add(MediaReference.Kind.IMAGE);
    }
    List<MediaReference> refs = new ArrayList<>();
    for (var kind : kinds) refs.add(new MediaReference(targetUrl, kind, null));

    ContentState state;
    if (!content.isBlank()) state = partial ? ContentState.PARTIAL : ContentState.PRESENT;
    else if (kinds.contains(MediaReference.Kind.IMAGE)) state = ContentState.NO_CAPTION;
    else state = ContentState.UNAVAILABLE;

    SourcePost post =
        new SourcePost(
            "plugin-pending", targetUrl, null, content, state, published, observed, refs);
    return new SourcePost(
        FacebookPostIdentity.pluginId(pageUrl, post),
        targetUrl,
        null,
        content,
        state,
        published,
        observed,
        refs);
  }

  private static URI resolvePluginPostUrl(JsonNode item, URI pageUrl) {
    List<String> photoUrls = new ArrayList<>();
    String single = text(item.get("photoURL"));
    if (single != null) photoUrls.add(single);
    JsonNode album = item.get("albumPhotoURLs");
    if (album != null && album.isArray() && !album.isEmpty()) {
      String first = text(album.get(0));
      if (first != null) photoUrls.add(first);
    }
    for (String candidate : photoUrls) {
      var matcher = FB_PHOTO_FBID.matcher(candidate);
      if (matcher.find()) {
        return URI.create("https://www.facebook.com/photo/?fbid=" + matcher.group(1));
      }
    }
    return pageUrl;
  }

  public static SourcePage embedded(String html, String handle, Instant observed)
      throws SourceAccessException {
    List<String> records = new ArrayList<>();
    var doc = Jsoup.parse(html);
    for (var script : doc.select("script[type=application/json]")) {
      try {
        for (JsonNode record : documents(script.data()))
          records.add(JSON.writeValueAsString(Map.of("data", record)));
      } catch (SourceAccessException ignored) {
      }
    }
    if (records.isEmpty()) throw failure();
    return parse(String.join("\n", records), handle, observed);
  }

  public static String resolvePageId(String html, String handle) throws SourceAccessException {
    var doc = Jsoup.parse(html);
    Set<String> ids = new LinkedHashSet<>();
    for (var meta : doc.select("meta[property=al:android:url],meta[property=al:ios:url]")) {
      String value = meta.attr("content");
      if (value.matches("fb://profile/[1-9][0-9]*"))
        ids.add(value.substring("fb://profile/".length()));
    }
    for (var script : doc.select("script[type=application/json]")) {
      try {
        for (JsonNode node : documents(script.data())) resolve(node, handle, ids, 0);
      } catch (SourceAccessException ignored) {
      }
    }
    if (ids.size() != 1) throw failure();
    return ids.iterator().next();
  }

  private static void resolve(JsonNode node, String handle, Set<String> ids, int depth) {
    if (depth > 64) return;
    if (node.isObject()) {
      if (handle.equalsIgnoreCase(text(node.get("userVanity")))) {
        String id = text(node.get("userID"));
        if (id != null && id.matches("[1-9][0-9]*")) ids.add(id);
      }
      for (var entry : node.properties()) resolve(entry.getValue(), handle, ids, depth + 1);
    } else if (node.isArray()) for (JsonNode child : node) resolve(child, handle, ids, depth + 1);
  }

  private static SourceAccessException failure() {
    return new SourceAccessException(SourceAccessException.Code.PARSE_ERROR);
  }
}
