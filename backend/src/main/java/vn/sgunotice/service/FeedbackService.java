package vn.sgunotice.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.sgunotice.dto.AdminFeedbackView;
import vn.sgunotice.dto.FeedbackCategory;
import vn.sgunotice.dto.FeedbackReceipt;
import vn.sgunotice.dto.FeedbackStatus;
import vn.sgunotice.dto.FeedbackSubmission;
import vn.sgunotice.repository.FeedbackRepository;

/**
 * Handles public user feedback submissions with bounded per-IP rate limiting and honeypot checks,
 * plus admin review/status/delete operations.
 */
@Service
@Profile("!foundation")
public class FeedbackService {
  private static final int MIN_MESSAGE_LENGTH = 5;
  private static final int MAX_MESSAGE_LENGTH = 1000;
  private static final int MAX_CONTACT_LENGTH = 120;
  private static final int MAX_ADMIN_LIST = 100;
  private static final int MAX_PER_WINDOW = 3;
  private static final long WINDOW_NANOS = Duration.ofMinutes(15).toNanos();
  private static final int MAX_TRACKED_IPS = 2048;

  private record Window(long startedAt, int count) {}

  private final FeedbackRepository repository;
  private final Clock clock;
  private final Map<String, Window> windows = new LinkedHashMap<>();

  public FeedbackService(FeedbackRepository repository, Clock clock) {
    this.repository = repository;
    this.clock = clock;
  }

  @Transactional
  public FeedbackReceipt submit(FeedbackSubmission input, String remoteAddress) {
    if (input == null) {
      throw new OperationException(400, "INVALID_FEEDBACK");
    }
    if (input.website() != null && !input.website().isBlank()) {
      throw new OperationException(400, "INVALID_FEEDBACK");
    }
    FeedbackCategory category = parseCategory(input.category());
    String message = cleanMessage(input.message());
    String contact = cleanContact(input.contact());
    checkRateLimit(remoteAddress);

    UUID id = UUID.randomUUID();
    Instant now = clock.instant();
    repository.insert(id, category, message, contact, now);
    return new FeedbackReceipt(id, category, FeedbackStatus.NEW, now);
  }

  @Transactional(readOnly = true)
  public List<AdminFeedbackView> listForAdmin(String rawStatus) {
    FeedbackStatus status = null;
    if (rawStatus != null && !rawStatus.isBlank()) {
      try {
        status = FeedbackStatus.valueOf(rawStatus.trim().toUpperCase(Locale.ROOT));
      } catch (IllegalArgumentException ex) {
        throw new OperationException(400, "INVALID_FEEDBACK_STATUS");
      }
    }
    return repository.list(status, MAX_ADMIN_LIST);
  }

  @Transactional
  public AdminFeedbackView updateStatus(UUID id, String rawStatus, String actor) {
    if (rawStatus == null || rawStatus.isBlank()) {
      throw new OperationException(400, "INVALID_FEEDBACK_STATUS");
    }
    FeedbackStatus status;
    try {
      status = FeedbackStatus.valueOf(rawStatus.trim().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException ex) {
      throw new OperationException(400, "INVALID_FEEDBACK_STATUS");
    }
    if (!repository.updateStatus(id, status)) {
      throw new OperationException(404, "FEEDBACK_NOT_FOUND");
    }
    repository.audit(actor, "UPDATE_FEEDBACK_STATUS", id, status.name());
    return repository.findById(id);
  }

  @Transactional
  public void delete(UUID id, String actor) {
    if (!repository.deleteById(id)) {
      throw new OperationException(404, "FEEDBACK_NOT_FOUND");
    }
    repository.audit(actor, "DELETE_FEEDBACK", id, "DELETED");
  }

  public void resetRateLimitForTests() {
    synchronized (windows) {
      windows.clear();
    }
  }

  private void checkRateLimit(String remoteAddress) {
    String key = (remoteAddress == null || remoteAddress.isBlank()) ? "unknown" : remoteAddress;
    long now = System.nanoTime();
    synchronized (windows) {
      windows.entrySet().removeIf(e -> now - e.getValue().startedAt() > WINDOW_NANOS);
      Window previous = windows.get(key);
      if (previous == null && windows.size() >= MAX_TRACKED_IPS) {
        throw new OperationException(429, "FEEDBACK_RATE_LIMITED");
      }
      Window next =
          previous == null
              ? new Window(now, 1)
              : new Window(previous.startedAt(), previous.count() + 1);
      if (next.count() > MAX_PER_WINDOW) {
        throw new OperationException(429, "FEEDBACK_RATE_LIMITED");
      }
      windows.put(key, next);
    }
  }

  private static FeedbackCategory parseCategory(String raw) {
    if (raw == null || raw.isBlank()) {
      throw new OperationException(400, "INVALID_FEEDBACK_CATEGORY");
    }
    try {
      return FeedbackCategory.valueOf(raw.trim().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException ex) {
      throw new OperationException(400, "INVALID_FEEDBACK_CATEGORY");
    }
  }

  private static String cleanMessage(String raw) {
    if (raw == null) {
      throw new OperationException(400, "INVALID_FEEDBACK_MESSAGE");
    }
    String normalized = raw.replace("\r\n", "\n").replace('\r', '\n').trim();
    if (normalized.length() < MIN_MESSAGE_LENGTH || normalized.length() > MAX_MESSAGE_LENGTH) {
      throw new OperationException(400, "INVALID_FEEDBACK_MESSAGE");
    }
    if (hasUnsafeControlChars(normalized, true)) {
      throw new OperationException(400, "INVALID_FEEDBACK_MESSAGE");
    }
    return normalized;
  }

  private static String cleanContact(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    String trimmed = raw.trim();
    if (trimmed.length() > MAX_CONTACT_LENGTH || hasUnsafeControlChars(trimmed, false)) {
      throw new OperationException(400, "INVALID_FEEDBACK_CONTACT");
    }
    return trimmed;
  }

  private static boolean hasUnsafeControlChars(String value, boolean allowNewlines) {
    for (int i = 0; i < value.length(); i++) {
      char ch = value.charAt(i);
      if (ch == '\0' || ch == 0x7f) return true;
      if (ch < 0x20 && !(allowNewlines && (ch == '\n' || ch == '\t'))) return true;
    }
    return false;
  }
}
