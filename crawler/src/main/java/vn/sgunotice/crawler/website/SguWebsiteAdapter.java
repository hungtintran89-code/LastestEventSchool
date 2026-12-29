package vn.sgunotice.crawler.website;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.regex.*;
import org.jsoup.Jsoup;
import org.jsoup.nodes.*;
import tools.jackson.databind.json.JsonMapper;
import vn.sgunotice.crawler.model.*;
import vn.sgunotice.crawler.spi.*;
import vn.sgunotice.crawler.transport.*;

public final class SguWebsiteAdapter implements SourceAdapter {
  private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
  private static final Pattern VIET_DATE = Pattern.compile("(\\d{1,2}/\\d{1,2}/\\d{4})");
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private final HttpTransport http;
  private final Clock clock;

  public SguWebsiteAdapter(HttpTransport http, Clock clock) {
    this.http = http;
    this.clock = clock;
  }

  public SourceKind kind() {
    return SourceKind.WEBSITE;
  }

  public SourcePage fetch(SourceRequest request) throws SourceAccessException {
    validateSite(request.url());
    if (request.kind() != kind())
      throw new SourceAccessException(SourceAccessException.Code.INVALID_RESPONSE);
    List<String> pending = new ArrayList<>(), visited = new ArrayList<>();
    URI current = request.url();
    if (request.cursor() != null) {
      try {
        if (request.cursor().length() > 8192) throw new IllegalArgumentException();
        var state = JSON.readTree(Base64.getUrlDecoder().decode(request.cursor()));
        if (state.path("v").asInt() != 1) throw new IllegalArgumentException();
        for (var item : state.path("pending")) pending.add(item.asString());
        for (var item : state.path("visited")) visited.add(item.asString());
        if (pending.isEmpty() || pending.size() > 12 || visited.size() > 100)
          throw new IllegalArgumentException();
        current = URI.create(pending.removeFirst());
        if (!current.getHost().equalsIgnoreCase(request.url().getHost()))
          throw new IllegalArgumentException();
      } catch (Exception e) {
        throw new SourceAccessException(SourceAccessException.Code.INVALID_RESPONSE);
      }
    }
    validateSite(current);
    if (visited.contains(current.toString()))
      throw new SourceAccessException(SourceAccessException.Code.INVALID_RESPONSE);
    visited.add(current.toString());
    HttpTransport.Response response = http.request("GET", current, Map.of(), null);
    SourcePage parsed = parse(response.text(), current, clock.instant());
    if (parsed.nextCursor() != null) {
      for (String next : parsed.nextCursor().split("\\n"))
        if (!visited.contains(next) && !pending.contains(next)) pending.add(next);
    }
    String cursor = null;
    if (!pending.isEmpty())
      cursor =
          Base64.getUrlEncoder()
              .withoutPadding()
              .encodeToString(
                  JSON.writeValueAsBytes(Map.of("v", 1, "pending", pending, "visited", visited)));
    List<String> warnings = new ArrayList<>(parsed.warningCodes());
    List<SourcePost> posts = new ArrayList<>(parsed.posts());
    int details = 0;
    for (int i = 0; i < posts.size() && details < Math.min(request.pageSize(), 5); i++) {
      SourcePost post = posts.get(i);
      if ((post.contentState() != ContentState.PARTIAL
              && post.contentState() != ContentState.UNAVAILABLE)
          || post.originalUrl().getPath().toLowerCase(Locale.ROOT).endsWith(".pdf")) continue;
      try {
        details++;
        var detail = http.request("GET", post.originalUrl(), Map.of(), null);
        Document doc = Jsoup.parse(detail.text(), post.originalUrl().toString());
        Element body =
            doc.selectFirst(
                post.originalUrl().getHost().equalsIgnoreCase("ctsv.sgu.edu.vn")
                    ? "section.container.content"
                    : "article .entry-content");
        if (body == null) {
          warnings.add("DETAIL_CONTENT_UNAVAILABLE");
          continue;
        }
        body.select("script,style,form,nav,footer").remove();
        String text = body.wholeText().strip();
        List<MediaReference> media = references(body, post.originalUrl());
        if (text.length() > 200000) {
          text = text.substring(0, 200000);
          warnings.add("CAPTION_PARTIAL");
        }
        posts.set(
            i,
            new SourcePost(
                post.externalId(),
                post.originalUrl(),
                post.title(),
                text,
                text.isBlank()
                    ? (media.stream().anyMatch(m -> m.kind() == MediaReference.Kind.IMAGE)
                        ? ContentState.NO_CAPTION
                        : ContentState.UNAVAILABLE)
                    : text.length() >= 200000 ? ContentState.PARTIAL : ContentState.PRESENT,
                post.publishedAt(),
                post.observedAt(),
                media,
                post.publicationPrecision()));
      } catch (SourceAccessException e) {
        warnings.add("DETAIL_" + e.code().name());
        return new SourcePage(posts, cursor, SourcePage.Boundary.UNKNOWN, distinct(warnings));
      }
    }
    return new SourcePage(
        posts,
        cursor,
        cursor == null ? SourcePage.Boundary.END_REPORTED : SourcePage.Boundary.MORE,
        distinct(warnings));
  }

  public static void validateSite(URI uri) throws SourceAccessException {
    SafeHttpTransport.validateUri(uri);
    if (!Set.of("fit.sgu.edu.vn", "ctsv.sgu.edu.vn")
        .contains(uri.getHost().toLowerCase(Locale.ROOT)))
      throw new SourceAccessException(SourceAccessException.Code.INVALID_RESPONSE);
    if (uri.getHost().equalsIgnoreCase("fit.sgu.edu.vn") && !uri.getPath().startsWith("/site/"))
      throw new SourceAccessException(SourceAccessException.Code.INVALID_RESPONSE);
    if (uri.getHost().equalsIgnoreCase("ctsv.sgu.edu.vn")
        && !(uri.getPath().equals("/")
            || uri.getPath().startsWith("/chucnang/tintruoc")
            || uri.getPath().startsWith("/data/")))
      throw new SourceAccessException(SourceAccessException.Code.INVALID_RESPONSE);
  }

  public static SourcePage parse(String html, URI base, Instant observed)
      throws SourceAccessException {
    Document doc = Jsoup.parse(html, base.toString());
    String title = doc.title().toLowerCase(Locale.ROOT);
    if (html.contains("cf-chl-")
        || html.contains("/cdn-cgi/challenge-platform")
        || title.contains("just a moment")
        || doc.text().contains("Please wait while your request is being verified"))
      throw new SourceAccessException(SourceAccessException.Code.BLOCKED);
    doc.select("script,style,form").remove();
    List<SourcePost> posts = new ArrayList<>();
    List<String> warnings = new ArrayList<>(), next = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    if (base.getHost().equalsIgnoreCase("ctsv.sgu.edu.vn")) {
      for (Element link : doc.select("a.lkvb1[href]")) {
        URI url = resolve(base, link.attr("href"));
        if (url == null || !url.getPath().startsWith("/data/")) continue;
        String name = link.text().replaceFirst("^\\s*>\\s*", "").strip();
        if (name.isEmpty() || !seen.add(url.toString())) continue;
        Element row = link.closest("div.vb16xanh");
        Instant published = null;
        if (row != null && row.selectFirst(".vb14xanh") != null) {
          Matcher m = VIET_DATE.matcher(row.selectFirst(".vb14xanh").text());
          if (m.find())
            try {
              published =
                  LocalDate.parse(
                          m.group(1),
                          DateTimeFormatter.ofPattern("d/M/uuuu")
                              .withResolverStyle(java.time.format.ResolverStyle.STRICT))
                      .atStartOfDay(VIETNAM)
                      .toInstant();
            } catch (DateTimeParseException ignored) {
              warnings.add("INVALID_PUBLISHED_AT");
            }
        }
        List<MediaReference> media =
            url.getPath().toLowerCase(Locale.ROOT).endsWith(".pdf")
                ? List.of(new MediaReference(url, MediaReference.Kind.PDF, null))
                : List.of();
        posts.add(
            new SourcePost(
                id(url),
                url,
                name,
                "",
                ContentState.UNAVAILABLE,
                published,
                observed,
                media,
                published == null ? PublicationPrecision.UNKNOWN : PublicationPrecision.DAY));
        warnings.add(media.isEmpty() ? "CONTENT_UNAVAILABLE" : "PDF_CONTENT_NOT_FETCHED");
      }
      for (Element link : doc.select("a.lkvb1[href]")) {
        URI url = resolve(base, link.attr("href"));
        if (url != null
            && url.getPath().startsWith("/chucnang/tintruoc")
            && !next.contains(url.toString())
            && !url.equals(base)) next.add(url.toString());
      }
      warnings.add("PUBLICATION_DATE_ONLY");
    } else {
      for (Element article : doc.select("article,.thim-list-posts .item-post")) {
        Element link =
            article.selectFirst("a.article-title[href],.entry-title a[href],h2 a[href],h1 a[href]");
        if (link == null) continue;
        URI url = resolve(base, link.attr("href"));
        if (url == null || !seen.add(url.toString())) continue;
        Element time = article.selectFirst("time[datetime]");
        Instant published = null;
        PublicationPrecision precision = PublicationPrecision.UNKNOWN;
        if (time != null)
          try {
            String value = time.attr("datetime");
            if (value.matches("\\d{4}-\\d{2}-\\d{2}")) {
              published = LocalDate.parse(value).atStartOfDay(VIETNAM).toInstant();
              precision = PublicationPrecision.DAY;
              warnings.add("PUBLICATION_DATE_ONLY");
            } else {
              published = OffsetDateTime.parse(value).toInstant();
              precision = PublicationPrecision.SECOND;
            }
          } catch (DateTimeParseException ignored) {
            warnings.add("INVALID_PUBLISHED_AT");
          }
        if (time == null && article.selectFirst(".article-date") != null) {
          Element date = article.selectFirst(".article-date");
          try {
            int day = Integer.parseInt(date.selectFirst(".day").text());
            String month = date.selectFirst(".month").text();
            if (!month.matches("Th[0-9]{1,2}")) throw new IllegalArgumentException();
            int year = Integer.parseInt(date.selectFirst(".year").text());
            published =
                LocalDate.of(year, Integer.parseInt(month.substring(2)), day)
                    .atStartOfDay(VIETNAM)
                    .toInstant();
            precision = PublicationPrecision.DAY;
            warnings.add("PUBLICATION_DATE_ONLY");
          } catch (RuntimeException ignored) {
            warnings.add("INVALID_PUBLISHED_AT");
          }
        }
        Element content = article.selectFirst(".entry-content");
        boolean full = content != null;
        if (content == null) content = article.selectFirst(".entry-summary,.entry-excerpt");
        if (content != null) content.select("script,style,form,nav").remove();
        String text = content == null ? "" : content.wholeText().strip();
        if (text.length() > 200000) {
          text = text.substring(0, 200000);
          full = false;
        }
        ContentState state =
            text.isBlank()
                ? ContentState.UNAVAILABLE
                : (full ? ContentState.PRESENT : ContentState.PARTIAL);
        posts.add(
            new SourcePost(
                id(url), url, link.text(), text, state, published, observed, List.of(), precision));
      }
      Element link = doc.selectFirst("a.next[href],a[rel=next][href]");
      if (link != null) {
        URI url = resolve(base, link.attr("href"));
        if (url != null && !url.equals(base)) next.add(url.toString());
      }
      if (!doc.select(".thim-list-posts .item-post").isEmpty()) {
        warnings.add("HOMEPAGE_CATEGORY_WINDOW");
        for (Element category : doc.select("a[href]")) {
          URI url = resolve(base, category.attr("href"));
          if (url != null
              && url.getPath().equals("/site/category/thong-bao/")
              && !url.equals(base)
              && !next.contains(url.toString())) next.add(url.toString());
        }
      }
    }
    if (posts.isEmpty())
      throw new SourceAccessException(SourceAccessException.Code.INVALID_RESPONSE);
    posts.sort(
        Comparator.comparing(
                (SourcePost p) -> p.publishedAt() == null ? p.observedAt() : p.publishedAt())
            .reversed()
            .thenComparing(SourcePost::externalId));
    return new SourcePage(
        posts,
        next.isEmpty() ? null : String.join("\n", next),
        next.isEmpty() ? SourcePage.Boundary.END_REPORTED : SourcePage.Boundary.MORE,
        distinct(warnings));
  }

  private static URI resolve(URI base, String value) {
    try {
      URI uri = base.resolve(value.strip()).normalize();
      if (!uri.getHost().equalsIgnoreCase(base.getHost())) return null;
      validateSite(uri);
      return uri;
    } catch (Exception ignored) {
      return null;
    }
  }

  private static List<MediaReference> references(Element body, URI base) {
    Map<String, MediaReference> refs = new LinkedHashMap<>();
    for (Element element : body.select("img[src],a[href],iframe[src],embed[src],object[data]")) {
      if (refs.size() >= 30) break;
      String value =
          element.hasAttr("href")
              ? element.attr("href")
              : element.hasAttr("src") ? element.attr("src") : element.attr("data");
      try {
        URI url = base.resolve(value.strip()).normalize();
        SourcePost.requireHttps(url);
        if (url.toString().length() > 2048) continue;
        MediaReference.Kind kind =
            element.tagName().equals("img")
                ? MediaReference.Kind.IMAGE
                : url.getPath().toLowerCase(Locale.ROOT).endsWith(".pdf")
                    ? MediaReference.Kind.PDF
                    : MediaReference.Kind.LINK;
        refs.putIfAbsent(url.toString(), new MediaReference(url, kind, null));
      } catch (IllegalArgumentException ignored) {
      }
    }
    return List.copyOf(refs.values());
  }

  private static String id(URI uri) {
    try {
      return "url:"
          + HexFormat.of()
              .formatHex(
                  MessageDigest.getInstance("SHA-256")
                      .digest(uri.toString().getBytes(StandardCharsets.UTF_8)));
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  private static List<String> distinct(List<String> values) {
    return values.stream().distinct().toList();
  }
}
