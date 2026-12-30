package vn.sgunotice.service;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import vn.sgunotice.crawler.model.ContentState;
import vn.sgunotice.dto.TelegramOutboxCandidate;

/** Formats safe plain-text Telegram channel announcements without HTML/Markdown injection. */
public final class TelegramMessageFormatter {
  private static final ZoneId VN_TZ = ZoneId.of("Asia/Ho_Chi_Minh");
  private static final DateTimeFormatter DAY_FMT =
      DateTimeFormatter.ofPattern("dd/MM/yyyy").withZone(VN_TZ);
  private static final DateTimeFormatter SECOND_FMT =
      DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(VN_TZ);
  private static final int MAX_TELEGRAM_TEXT = 4000;

  private TelegramMessageFormatter() {}

  public static String formatAnnouncement(TelegramOutboxCandidate item) {
    ContentState state = parseState(item.contentState());
    String label = ExcerptBuilder.buildLabel(item.title(), item.contentText(), state);
    String excerpt = ExcerptBuilder.buildExcerpt(item.contentText(), state);

    StringBuilder sb = new StringBuilder(512);
    sb.append("📢 ").append(cleanInline(item.sourceName()));
    if (Boolean.TRUE.equals(item.hasDrl())) {
      sb.append(" [+ĐRL]");
    }
    sb.append("\n\n").append(label);
    if (!excerpt.isEmpty() && !excerpt.equals(label)) {
      sb.append("\n").append(excerpt);
    }
    sb.append("\n\n🕒 ").append(formatTime(item.publishedAt(), item.publicationPrecision()));
    sb.append("\n🔗 ").append(item.originalUrl());

    String message = sb.toString();
    if (message.length() > MAX_TELEGRAM_TEXT) {
      return message.substring(0, MAX_TELEGRAM_TEXT - 1) + "\u2026";
    }
    return message;
  }

  public static String formatTestMessage(Instant now) {
    return "[TEST] Bảng tin sự kiện — Kiểm tra kết nối kênh Telegram thành công lúc "
        + SECOND_FMT.format(now)
        + " (giờ VN).";
  }

  private static String formatTime(Instant publishedAt, String precision) {
    if (publishedAt == null) {
      return "Chưa rõ thời gian đăng";
    }
    if ("DAY".equals(precision)) {
      return DAY_FMT.format(publishedAt) + " (chỉ có ngày đăng)";
    }
    return SECOND_FMT.format(publishedAt) + " (giờ VN)";
  }

  private static ContentState parseState(String raw) {
    try {
      return ContentState.valueOf(raw);
    } catch (Exception ex) {
      return ContentState.UNAVAILABLE;
    }
  }

  private static String cleanInline(String raw) {
    if (raw == null) {
      return "Bảng tin sự kiện";
    }
    return raw.replaceAll("[\\p{Cntrl}\\s]+", " ").trim();
  }
}
