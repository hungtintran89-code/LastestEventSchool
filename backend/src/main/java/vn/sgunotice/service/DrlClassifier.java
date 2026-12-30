package vn.sgunotice.service;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;
import vn.sgunotice.crawler.model.ContentState;

/**
 * Tier-1 Vietnamese textual rules for DRL classification (D-26 / D-29). Handles clear positive and
 * negative posts locally in <1ms, and flags ambiguous gray-zone posts for optional Tier-2 AI.
 */
public final class DrlClassifier {
  public static final String VERSION = "drl-waterfall-2";
  private static final String POINTS = "(?:diem\\s+ren\\s+luyen|(?:diem\\s+)?drl)";
  private static final String AWARD =
      "(?:(?:cong|tich\\s+luy|tang|nhan|huong)\\s+(?:them\\s+)?(?:\\+?\\s*\\d+(?:[.,]\\d+)?\\s*)?"
          + POINTS
          + "|(?:ghi\\s+nhan|cong\\s+nhan|tinh)\\s+(?:(?:vao|cho)\\s+)?"
          + POINTS
          + "|(?:\\+\\s*\\d+(?:[.,]\\d+)?\\s*(?:diem\\s+)?(?:drl|diem\\s+ren\\s+luyen))"
          + "|(?:(?:drl|diem\\s+ren\\s+luyen)\\s*[:\\-]\\s*(?:co|\\+?\\s*\\d+(?:[.,]\\d+)?)))";
  private static final Pattern POSITIVE = Pattern.compile("\\b" + AWARD + "\\b");
  private static final Pattern NEGATIVE =
      Pattern.compile(
          "\\b(?:khong|chua|khong\\s+con)\\s+(?:duoc\\s+|ap\\s+dung\\s+)?" + AWARD + "\\b");
  private static final Pattern MENTION = Pattern.compile("\\b(?:drl|diem\\s+ren\\s+luyen)\\b");
  private static final Pattern UNCERTAIN =
      Pattern.compile(
          "\\b(?:du\\s+kien|co\\s+the|de\\s+xuat|cho\\s+duyet|gia\\s+su|vi\\s+du|chua\\s+xac\\s+nhan|xem\\s+xet)\\b");
  private static final Pattern ADMIN =
      Pattern.compile(
          "\\b(?:cham\\s+diem|tu\\s+danh\\s+gia|phuc\\s+khao|khieu\\s+nai|ket\\s+qua\\s+danh\\s+gia|huong\\s+dan\\s+cham|nop\\s+diem)\\b");
  private static final Pattern OTHER_NEGATION = Pattern.compile("\\b(?:khong|chua|huy|ngung)\\b");
  private static final Pattern ACTIVITY =
      Pattern.compile(
          "\\b(?:hoi\\s+thao|toa\\s+dam|talkshow|workshop|cuoc\\s+thi|tinh\\s+nguyen|hien\\s+mau|shcd|sinh\\s+hoat\\s+cong\\s+dan|ngoai\\s+khoa|dien\\s+dan|chuyen\\s+de|tap\\s+huan|minigame)\\b");
  private static final Pattern BENEFIT =
      Pattern.compile(
          "\\b(?:quyen\\s+loi|giay\\s+chung\\s+nhan|minh\\s+chung|diem\\s+cong|cong\\s+diem|diem\\s+hoat\\s+dong|muc\\s+[1-5])\\b");

  public record Decision(
      Boolean hasDrl, String status, String reason, String evidence, boolean aiCandidate) {
    public Decision(Boolean hasDrl, String status, String reason, String evidence) {
      this(hasDrl, status, reason, evidence, false);
    }
  }

  private DrlClassifier() {}

  public static Decision classify(String title, String content, ContentState state) {
    if (state != ContentState.PRESENT || content == null || content.isBlank())
      return review("INCOMPLETE_CONTENT", null, false);
    String all = (title == null ? "" : title + "\n") + content;
    boolean positive = false, negative = false, uncertain = false;
    String evidence = null;
    for (String clause : all.split("(?:\\R+|(?<=[!?;])\\s+|(?<=[.])\\s+(?=\\p{Lu}))")) {
      String normalized = normalize(clause);
      if (!MENTION.matcher(normalized).find()) continue;
      String withoutNegative = NEGATIVE.matcher(normalized).replaceAll(" ");
      if (!withoutNegative.equals(normalized)) negative = true;
      if (POSITIVE.matcher(withoutNegative).find()) {
        if (clause.length() > 2000
            || clause.contains("?")
            || UNCERTAIN.matcher(normalized).find()
            || ADMIN.matcher(normalized).find()
            || OTHER_NEGATION
                .matcher(
                    withoutNegative.replace("khong chi", "").replace("khong diem danh dum", ""))
                .find()) {
          uncertain = true;
        } else {
          positive = true;
          if (evidence == null) evidence = clause.strip();
        }
      }
    }
    if (uncertain || positive && negative) return review("AMBIGUOUS_CONTEXT", evidence, true);
    if (positive) return new Decision(true, "CLASSIFIED", "EXPLICIT_AWARD", evidence, false);
    if (negative) return new Decision(false, "CLASSIFIED", "EXPLICIT_NO_AWARD", null, false);
    String normalizedAll = normalize(all);
    if (MENTION.matcher(normalizedAll).find() && ADMIN.matcher(normalizedAll).find())
      return new Decision(false, "CLASSIFIED", "ASSESSMENT_NOTICE", null, false);
    if (MENTION.matcher(normalizedAll).find()) return review("AWARD_NOT_CONFIRMED", null, true);
    // Activity announcement with explicit benefit signals (e.g., giấy chứng nhận / mục 1..5 / quyền
    // lợi): Tier-1 stays conservatively false, while marking aiCandidate=true for Tier-2 AI check.
    boolean activityBenefitCandidate =
        ACTIVITY.matcher(normalizedAll).find() && BENEFIT.matcher(normalizedAll).find();
    return new Decision(false, "CLASSIFIED", "NO_AWARD_EVIDENCE", null, activityBenefitCandidate);
  }

  private static Decision review(String reason, String evidence, boolean aiCandidate) {
    return new Decision(null, "REVIEW", reason, evidence, aiCandidate);
  }

  static String normalize(String text) {
    return Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
        .replaceAll("\\p{M}+", "")
        .replace('đ', 'd')
        .replaceAll("\\p{Cf}", "")
        .replaceAll("(?U)\\s+", " ")
        .strip();
  }
}
