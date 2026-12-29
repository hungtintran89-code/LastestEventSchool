package vn.sgunotice.service;

import java.util.regex.Pattern;
import vn.sgunotice.crawler.model.ContentState;

/**
 * Builds safe, plain-text public labels (<= 160 code points) and excerpts (<= 280 code points)
 * without emitting raw HTML or inventing text for image-only/unavailable posts.
 */
public final class ExcerptBuilder {
  public static final int MAX_LABEL_CODE_POINTS = 160;
  public static final int MAX_EXCERPT_CODE_POINTS = 280;
  private static final String ELLIPSIS = "\u2026";
  private static final String NO_CAPTION_LABEL =
      "Thông báo dạng hình ảnh/media (không có nội dung chữ)";
  private static final String UNAVAILABLE_LABEL = "Thông báo chưa có nội dung hiển thị";
  private static final Pattern HORIZONTAL_SPACE = Pattern.compile("[ \\t\\x0B\\f]+");
  private static final Pattern ANY_WHITESPACE = Pattern.compile("\\s+");

  private ExcerptBuilder() {}

  public static String buildLabel(String title, String contentText, ContentState state) {
    String cleanTitle = normalizeSingleLine(title);
    if (!cleanTitle.isEmpty()) {
      return truncateCodePoints(cleanTitle, MAX_LABEL_CODE_POINTS);
    }

    if (state == ContentState.PRESENT || state == ContentState.PARTIAL) {
      String firstLine = firstNonBlankLine(contentText);
      if (!firstLine.isEmpty()) {
        return truncateCodePoints(firstLine, MAX_LABEL_CODE_POINTS);
      }
    }

    if (state == ContentState.NO_CAPTION) {
      return NO_CAPTION_LABEL;
    }
    return UNAVAILABLE_LABEL;
  }

  public static String buildExcerpt(String contentText, ContentState state) {
    if (state == ContentState.NO_CAPTION || state == ContentState.UNAVAILABLE) {
      return "";
    }
    String clean = normalizeSingleLine(contentText);
    if (clean.isEmpty()) {
      return "";
    }
    return truncateCodePoints(clean, MAX_EXCERPT_CODE_POINTS);
  }

  static String truncateCodePoints(String text, int maxCodePoints) {
    int count = text.codePointCount(0, text.length());
    if (count <= maxCodePoints) {
      return text;
    }
    int cutIndex = text.offsetByCodePoints(0, maxCodePoints - 1);
    String prefix = text.substring(0, cutIndex).stripTrailing();
    return prefix + ELLIPSIS;
  }

  private static String firstNonBlankLine(String raw) {
    if (raw == null || raw.isBlank()) {
      return "";
    }
    String stripped = stripControlCharsAndHtml(raw);
    for (String line : stripped.split("\\R")) {
      String collapsed = HORIZONTAL_SPACE.matcher(line).replaceAll(" ").trim();
      if (!collapsed.isEmpty()) {
        return collapsed;
      }
    }
    return "";
  }

  private static String normalizeSingleLine(String raw) {
    if (raw == null || raw.isBlank()) {
      return "";
    }
    String stripped = stripControlCharsAndHtml(raw);
    return ANY_WHITESPACE.matcher(stripped).replaceAll(" ").trim();
  }

  private static String stripControlCharsAndHtml(String raw) {
    // Scan once. A regex starting at each unmatched '<' can repeatedly scan
    // the rest of a large malformed caption before finding there is no '>'.
    StringBuilder plain = new StringBuilder(raw.length());
    for (int cursor = 0; cursor < raw.length(); ) {
      if (raw.charAt(cursor) == '<') {
        int end = raw.indexOf('>', cursor + 1);
        if (end < 0) {
          plain.append(raw, cursor, raw.length());
          break;
        }
        plain.append(' ');
        cursor = end + 1;
      } else {
        plain.append(raw.charAt(cursor++));
      }
    }
    String noTags = plain.toString();
    StringBuilder out = new StringBuilder(noTags.length());
    for (int i = 0; i < noTags.length(); i++) {
      char ch = noTags.charAt(i);
      if (ch == '\n' || ch == '\r' || ch == '\t' || (ch >= 0x20 && ch != 0x7f)) {
        out.append(ch);
      } else {
        out.append(' ');
      }
    }
    return out.toString();
  }
}
