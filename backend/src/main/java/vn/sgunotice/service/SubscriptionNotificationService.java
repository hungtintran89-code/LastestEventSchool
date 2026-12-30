package vn.sgunotice.service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import vn.sgunotice.config.MailProperties;
import vn.sgunotice.config.TelegramProperties;
import vn.sgunotice.crawler.model.ContentState;
import vn.sgunotice.dto.AdminDeliveryView;
import vn.sgunotice.dto.AdminNotificationSummaryView;
import vn.sgunotice.dto.AdminSubscriberView;
import vn.sgunotice.dto.SubscriberDeliveryCandidate;
import vn.sgunotice.dto.SubscriptionConfigView;
import vn.sgunotice.dto.SubscriptionReceiptView;
import vn.sgunotice.dto.SubscriptionRequestInput;
import vn.sgunotice.dto.SubscriptionVerifyInput;
import vn.sgunotice.dto.TelegramDispatchReport;
import vn.sgunotice.dto.TelegramOutboxCandidate;
import vn.sgunotice.dto.TelegramTestMessageResult;
import vn.sgunotice.repository.SubscriptionRepository;

/**
 * Orchestrates personal Telegram Chat ID & Email notification subscriptions (D-28): double opt-in
 * verification, 1-click unsubscribe, faculty + ALL/DRL_ONLY routing, and durable outbox delivery.
 */
@Service
@Profile("!foundation")
public class SubscriptionNotificationService {
  private static final Logger log = LoggerFactory.getLogger(SubscriptionNotificationService.class);
  private static final Set<String> VALID_STATES =
      Set.of("PENDING", "PROCESSING", "RETRY", "SENT", "UNCERTAIN", "DEAD", "CANCELLED");
  private static final Duration VERIFY_TTL = Duration.ofMinutes(15);
  private static final int MAX_VERIFY_ATTEMPTS = 5;
  private static final int MAX_REQUESTS_PER_WINDOW = 5;
  private static final long WINDOW_NANOS = Duration.ofMinutes(15).toNanos();
  private static final int MAX_TRACKED_KEYS = 4096;

  private record RateWindow(long startedAt, int count) {}

  private final SubscriptionRepository repository;
  private final TelegramBotClient telegramClient;
  private final SmtpMailClient mailClient;
  private final RuntimeSettingsService settings;
  private final Clock clock;
  private final SecureRandom random = new SecureRandom();
  private final Map<String, RateWindow> rateWindows = new LinkedHashMap<>();
  private final String workerId = "sub-worker-" + UUID.randomUUID().toString().substring(0, 8);
  private final ExecutorService instantExecutor =
      Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "sub-instant-dispatch");
        t.setDaemon(true);
        return t;
      });
  private final AtomicBoolean instantQueued = new AtomicBoolean(false);
  private final AtomicBoolean shuttingDown = new AtomicBoolean(false);

  public SubscriptionNotificationService(
      SubscriptionRepository repository,
      TelegramBotClient telegramClient,
      SmtpMailClient mailClient,
      RuntimeSettingsService settings,
      Clock clock) {
    this.repository = repository;
    this.telegramClient = telegramClient;
    this.mailClient = mailClient;
    this.settings = settings;
    this.clock = clock;
  }

  @jakarta.annotation.PreDestroy
  void shutdownInstantDispatcher() {
    shuttingDown.set(true);
    instantExecutor.shutdown();
    try {
      if (!instantExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
        instantExecutor.shutdownNow();
      }
    } catch (InterruptedException ex) {
      instantExecutor.shutdownNow();
      Thread.currentThread().interrupt();
    }
  }

  /**
   * Immediately wakes the single background notification sender right after a new announcement or
   * confirmed +DRL transaction commits so subscribers receive Telegram/Email within ~1-2 seconds
   * without waiting for the 30s polling tick (while keeping the durable outbox as safety net).
   */
  public void triggerAsyncDispatch() {
    if (shuttingDown.get() || !settings.telegram().dispatcherEnabled()) {
      return;
    }
    if (!instantQueued.compareAndSet(false, true)) {
      return;
    }
    try {
      instantExecutor.submit(() -> {
        try {
          int passes = 0;
          while (!shuttingDown.get() && passes < 5) {
            instantQueued.set(false);
            if (!settings.telegram().dispatcherEnabled()) {
              return;
            }
            TelegramDispatchReport rep = dispatchBatch();
            passes++;
            if (rep.claimed() == 0 && !instantQueued.get()) {
              break;
            }
          }
        } catch (RuntimeException ex) {
          log.warn(
              "Instant subscriber notification dispatch deferred; type={}",
              ex.getClass().getSimpleName());
        } finally {
          instantQueued.set(false);
        }
      });
    } catch (RejectedExecutionException ex) {
      instantQueued.set(false);
    }
  }

  public SubscriptionConfigView publicConfig() {
    TelegramProperties tg = settings.telegram();
    MailProperties mail = settings.mail();
    return new SubscriptionConfigView(tg.botConfigured(), tg.botUsername(), mail.isConfigured());
  }

  public SubscriptionReceiptView requestSubscription(
      SubscriptionRequestInput input, String remoteAddress) {
    if (input == null || (input.website() != null && !input.website().isBlank())) {
      throw new OperationException(400, "INVALID_SUBSCRIPTION");
    }
    String channel = parseChannel(input.channel());
    String scopeMode = parseScopeMode(input.scopeMode());
    String destination = normalizeAndValidateDestination(channel, input.destination());
    List<UUID> facultyIds =
        input.commonOnly() || input.facultyIds() == null
            ? List.of()
            : input.facultyIds().stream().distinct().toList();
    if (facultyIds.size() > 30) {
      throw new OperationException(400, "INVALID_SUBSCRIPTION_FACULTIES");
    }
    if (!facultyIds.isEmpty()
        && repository.countExistingFaculties(facultyIds) != facultyIds.size()) {
      throw new OperationException(404, "FACULTY_NOT_FOUND");
    }
    boolean effectiveCommonOnly = input.commonOnly() || facultyIds.isEmpty();
    boolean effectiveIncludeCommon = effectiveCommonOnly ? true : input.effectiveIncludeCommon();
    if (!input.effectiveIncludeCommon() && facultyIds.isEmpty()) {
      throw new OperationException(400, "EMPTY_SUBSCRIPTION_SCOPE");
    }

    String destHash = sha256Hex(channel + ":" + destination);
    checkRateLimit("ip:" + (remoteAddress == null ? "unknown" : remoteAddress));
    checkRateLimit("dst:" + destHash);

    TelegramProperties tg = settings.telegram();
    MailProperties mail = settings.mail();
    if ("TELEGRAM".equals(channel) && !tg.botConfigured()) {
      throw new OperationException(503, "TELEGRAM_NOT_CONFIGURED");
    }
    if ("EMAIL".equals(channel) && !mail.isConfigured()) {
      throw new OperationException(503, "EMAIL_NOT_CONFIGURED");
    }

    Instant now = clock.instant();
    Instant expiresAt = now.plus(VERIFY_TTL);
    String code = generateSixDigitCode();
    String rawVerifyToken = generateToken(24);
    String rawUnsubToken = generateToken(24);

    UUID id =
        repository.upsertPending(
            channel,
            destination,
            destHash,
            scopeMode,
            effectiveCommonOnly,
            effectiveIncludeCommon,
            facultyIds,
            sha256Hex(code),
            sha256Hex(rawVerifyToken),
            expiresAt,
            rawUnsubToken,
            now);

    if ("TELEGRAM".equals(channel)) {
      String text = formatTelegramVerificationMessage(code, scopeMode);
      TelegramBotClient.SendResult res = telegramClient.sendMessageTo(destination, text);
      if (res.outcome() == TelegramBotClient.Outcome.PERMANENT) {
        throw new OperationException(422, "TELEGRAM_CHAT_UNREACHABLE");
      }
      if (res.outcome() != TelegramBotClient.Outcome.SENT) {
        throw new OperationException(503, "TELEGRAM_VERIFICATION_FAILED");
      }
    } else {
      String verifyLink = buildPublicUrl("verifySub", rawVerifyToken);
      String subject = "[Bảng tin sự kiện] Mã xác nhận đăng ký thông báo: " + code;
      String body = formatEmailVerificationBody(code, verifyLink, scopeMode);
      SmtpMailClient.SendResult res = mailClient.sendPlainText(destination, subject, body);
      if (res.outcome() == SmtpMailClient.Outcome.PERMANENT) {
        throw new OperationException(422, "EMAIL_REJECTED");
      }
      if (res.outcome() != SmtpMailClient.Outcome.SENT) {
        throw new OperationException(503, "EMAIL_VERIFICATION_FAILED");
      }
    }

    return new SubscriptionReceiptView(
        id,
        channel,
        maskDestination(channel, destination),
        scopeMode,
        effectiveCommonOnly,
        "PENDING_VERIFY",
        expiresAt);
  }

  public SubscriptionReceiptView verify(SubscriptionVerifyInput input) {
    if (input == null) {
      throw new OperationException(400, "INVALID_VERIFICATION");
    }
    Instant now = clock.instant();
    SubscriptionRepository.SubscriptionRow row;
    boolean matched;

    if (input.token() != null && !input.token().isBlank()) {
      String tokenHash = sha256Hex(input.token().trim());
      row =
          repository
              .findByVerifyTokenHash(tokenHash)
              .orElseThrow(() -> new OperationException(404, "VERIFICATION_NOT_FOUND"));
      matched =
          row.verifyTokenHash() != null && constantTimeEquals(row.verifyTokenHash(), tokenHash);
    } else if (input.subscriptionId() != null && input.code() != null && !input.code().isBlank()) {
      String cleanedCode = input.code().trim();
      if (!cleanedCode.matches("[0-9]{6}")) {
        throw new OperationException(400, "INVALID_VERIFICATION_CODE");
      }
      row =
          repository
              .findById(input.subscriptionId())
              .orElseThrow(() -> new OperationException(404, "VERIFICATION_NOT_FOUND"));
      if (row.verifyCodeHash() == null) {
        throw new OperationException(409, "VERIFICATION_EXPIRED");
      }
      matched = constantTimeEquals(row.verifyCodeHash(), sha256Hex(cleanedCode));
    } else {
      throw new OperationException(400, "INVALID_VERIFICATION");
    }

    if (!"PENDING_VERIFY".equals(row.status())) {
      return new SubscriptionReceiptView(
          row.id(),
          row.channel(),
          maskDestination(row.channel(), row.destination()),
          row.scopeMode(),
          row.commonOnly(),
          row.status(),
          null);
    }
    if (row.verifyExpiresAt() == null || now.isAfter(row.verifyExpiresAt())) {
      repository.clearVerifyChallenge(row.id(), now);
      throw new OperationException(410, "VERIFICATION_EXPIRED");
    }
    if (row.verifyAttempts() >= MAX_VERIFY_ATTEMPTS) {
      repository.clearVerifyChallenge(row.id(), now);
      throw new OperationException(429, "VERIFICATION_ATTEMPTS_EXCEEDED");
    }
    if (!matched) {
      int attempts = repository.incrementVerifyAttempts(row.id(), now);
      if (attempts >= MAX_VERIFY_ATTEMPTS) {
        repository.clearVerifyChallenge(row.id(), now);
      }
      throw new OperationException(400, "VERIFICATION_CODE_MISMATCH");
    }

    repository.activate(row.id(), now);
    return new SubscriptionReceiptView(
        row.id(),
        row.channel(),
        maskDestination(row.channel(), row.destination()),
        row.scopeMode(),
        row.commonOnly(),
        "ACTIVE",
        null);
  }

  public SubscriptionReceiptView requestUnsubscribe(
      SubscriptionRequestInput input, String remoteAddress) {
    if (input == null || (input.website() != null && !input.website().isBlank())) {
      throw new OperationException(400, "INVALID_SUBSCRIPTION");
    }
    String channel = parseChannel(input.channel());
    String destination = normalizeAndValidateDestination(channel, input.destination());
    String destHash = sha256Hex(channel + ":" + destination);
    checkRateLimit("ip:" + (remoteAddress == null ? "unknown" : remoteAddress));
    checkRateLimit("unsub-dst:" + destHash);

    SubscriptionRepository.SubscriptionRow row =
        repository
            .findByChannelAndDestinationHash(channel, destHash)
            .filter(r -> "ACTIVE".equals(r.status()))
            .orElseThrow(() -> new OperationException(404, "SUBSCRIPTION_NOT_FOUND"));

    TelegramProperties tg = settings.telegram();
    MailProperties mail = settings.mail();
    if ("TELEGRAM".equals(channel) && !tg.botConfigured()) {
      throw new OperationException(503, "TELEGRAM_NOT_CONFIGURED");
    }
    if ("EMAIL".equals(channel) && !mail.isConfigured()) {
      throw new OperationException(503, "EMAIL_NOT_CONFIGURED");
    }

    Instant now = clock.instant();
    Instant expiresAt = now.plus(VERIFY_TTL);
    String code = generateSixDigitCode();
    repository.setVerifyChallenge(row.id(), sha256Hex(code), expiresAt, now);

    if ("TELEGRAM".equals(channel)) {
      String text =
          "[Bảng tin sự kiện] Mã xác nhận HỦY nhận thông báo của bạn là: "
              + code
              + "\nMã có hiệu lực trong 15 phút. Nếu bạn không yêu cầu hủy, hãy bỏ qua tin nhắn này.";
      TelegramBotClient.SendResult res = telegramClient.sendMessageTo(destination, text);
      if (res.outcome() == TelegramBotClient.Outcome.PERMANENT) {
        throw new OperationException(422, "TELEGRAM_CHAT_UNREACHABLE");
      }
      if (res.outcome() != TelegramBotClient.Outcome.SENT) {
        throw new OperationException(503, "TELEGRAM_VERIFICATION_FAILED");
      }
    } else {
      String unsubLink = buildPublicUrl("unsub", row.unsubscribeToken());
      String subject = "[Bảng tin sự kiện] Mã xác nhận hủy thông báo: " + code;
      String body = formatEmailUnsubscribeCodeBody(code, unsubLink);
      SmtpMailClient.SendResult res = mailClient.sendPlainText(destination, subject, body);
      if (res.outcome() == SmtpMailClient.Outcome.PERMANENT) {
        throw new OperationException(422, "EMAIL_REJECTED");
      }
      if (res.outcome() != SmtpMailClient.Outcome.SENT) {
        throw new OperationException(503, "EMAIL_VERIFICATION_FAILED");
      }
    }

    return new SubscriptionReceiptView(
        row.id(),
        channel,
        maskDestination(channel, destination),
        row.scopeMode(),
        row.commonOnly(),
        "PENDING_UNSUBSCRIBE",
        expiresAt);
  }

  public SubscriptionReceiptView verifyUnsubscribe(SubscriptionVerifyInput input) {
    if (input == null
        || input.subscriptionId() == null
        || input.code() == null
        || input.code().isBlank()) {
      throw new OperationException(400, "INVALID_VERIFICATION");
    }
    String cleanedCode = input.code().trim();
    if (!cleanedCode.matches("[0-9]{6}")) {
      throw new OperationException(400, "INVALID_VERIFICATION_CODE");
    }
    Instant now = clock.instant();
    SubscriptionRepository.SubscriptionRow row =
        repository
            .findById(input.subscriptionId())
            .orElseThrow(() -> new OperationException(404, "SUBSCRIPTION_NOT_FOUND"));
    if (!"ACTIVE".equals(row.status())) {
      return new SubscriptionReceiptView(
          row.id(),
          row.channel(),
          maskDestination(row.channel(), row.destination()),
          row.scopeMode(),
          row.commonOnly(),
          "UNSUBSCRIBED",
          null);
    }
    if (row.verifyCodeHash() == null
        || row.verifyExpiresAt() == null
        || now.isAfter(row.verifyExpiresAt())) {
      repository.clearVerifyChallenge(row.id(), now);
      throw new OperationException(410, "VERIFICATION_EXPIRED");
    }
    if (row.verifyAttempts() >= MAX_VERIFY_ATTEMPTS) {
      repository.clearVerifyChallenge(row.id(), now);
      throw new OperationException(429, "VERIFICATION_ATTEMPTS_EXCEEDED");
    }
    if (!constantTimeEquals(row.verifyCodeHash(), sha256Hex(cleanedCode))) {
      int attempts = repository.incrementVerifyAttempts(row.id(), now);
      if (attempts >= MAX_VERIFY_ATTEMPTS) {
        repository.clearVerifyChallenge(row.id(), now);
      }
      throw new OperationException(400, "VERIFICATION_CODE_MISMATCH");
    }

    repository.unsubscribe(row.id(), now);
    return new SubscriptionReceiptView(
        row.id(),
        row.channel(),
        maskDestination(row.channel(), row.destination()),
        row.scopeMode(),
        row.commonOnly(),
        "UNSUBSCRIBED",
        null);
  }

  public SubscriptionReceiptView unsubscribe(String rawToken) {
    if (rawToken == null || rawToken.isBlank() || rawToken.length() > 128) {
      throw new OperationException(400, "INVALID_UNSUBSCRIBE_TOKEN");
    }
    SubscriptionRepository.SubscriptionRow row =
        repository
            .findByUnsubscribeToken(rawToken.trim())
            .orElseThrow(() -> new OperationException(404, "SUBSCRIPTION_NOT_FOUND"));
    repository.unsubscribe(row.id(), clock.instant());
    return new SubscriptionReceiptView(
        row.id(),
        row.channel(),
        maskDestination(row.channel(), row.destination()),
        row.scopeMode(),
        row.commonOnly(),
        "UNSUBSCRIBED",
        null);
  }

  public TelegramDispatchReport dispatchBatch() {
    TelegramProperties tg = settings.telegram();
    MailProperties mail = settings.mail();
    Instant now = clock.instant();
    int reclaimed = repository.reclaimExpiredLeases(now);
    List<SubscriberDeliveryCandidate> claimed =
        repository.claimDue(workerId, now, now.plus(tg.leaseDuration()), tg.batchSize());
    int sent = 0, retried = 0, uncertain = 0, dead = 0;

    for (SubscriberDeliveryCandidate item : claimed) {
      Instant finish = clock.instant();
      if ("TELEGRAM".equals(item.channel())) {
        if (!tg.botConfigured()) {
          repository.markRetry(
              item.deliveryId(), workerId, finish.plusSeconds(300), "TELEGRAM_NOT_CONFIGURED");
          retried++;
          continue;
        }
        String text = formatTelegramAnnouncement(item);
        TelegramBotClient.SendResult res = telegramClient.sendMessageTo(item.destination(), text);
        switch (res.outcome()) {
          case SENT -> {
            repository.markSent(item.deliveryId(), workerId, res.messageId(), finish);
            sent++;
          }
          case RATE_LIMITED -> {
            if (item.attempts() >= tg.maxAttempts()) {
              repository.markDead(item.deliveryId(), workerId, res.errorCode());
              dead++;
            } else {
              repository.markRetry(
                  item.deliveryId(),
                  workerId,
                  finish.plusSeconds(res.retryAfterSeconds()),
                  res.errorCode());
              retried++;
            }
          }
          case RETRYABLE -> {
            if (item.attempts() >= tg.maxAttempts()) {
              repository.markDead(item.deliveryId(), workerId, res.errorCode());
              dead++;
            } else {
              long delaySec = Math.min(3600, 30L << Math.min(item.attempts() - 1, 6));
              repository.markRetry(
                  item.deliveryId(), workerId, finish.plusSeconds(delaySec), res.errorCode());
              retried++;
            }
          }
          case UNCERTAIN -> {
            repository.markUncertain(item.deliveryId(), workerId, res.errorCode());
            uncertain++;
          }
          case PERMANENT -> {
            repository.markDead(item.deliveryId(), workerId, res.errorCode());
            if ("TELEGRAM_FORBIDDEN".equals(res.errorCode())) {
              // User blocked the bot; unsubscribe cleanly so future posts do not fail repeatedly.
              repository.unsubscribe(item.subscriptionId(), finish);
            }
            dead++;
          }
        }
        if (res.outcome() != TelegramBotClient.Outcome.SENT) {
          log.warn(
              "Subscriber Telegram delivery non-OK deliveryId={} outcome={} code={} attempt={}",
              item.deliveryId(),
              res.outcome(),
              res.errorCode(),
              item.attempts());
        }
      } else {
        if (!mail.isConfigured()) {
          repository.markRetry(
              item.deliveryId(), workerId, finish.plusSeconds(300), "MAIL_NOT_CONFIGURED");
          retried++;
          continue;
        }
        String subject = formatEmailSubject(item);
        String body = formatEmailAnnouncement(item);
        SmtpMailClient.SendResult res = mailClient.sendPlainText(item.destination(), subject, body);
        switch (res.outcome()) {
          case SENT -> {
            repository.markSent(item.deliveryId(), workerId, res.messageId(), finish);
            sent++;
          }
          case RETRYABLE -> {
            if (item.attempts() >= tg.maxAttempts()) {
              repository.markDead(item.deliveryId(), workerId, res.errorCode());
              dead++;
            } else {
              long delaySec = Math.min(3600, 30L << Math.min(item.attempts() - 1, 6));
              repository.markRetry(
                  item.deliveryId(), workerId, finish.plusSeconds(delaySec), res.errorCode());
              retried++;
            }
          }
          case UNCERTAIN -> {
            repository.markUncertain(item.deliveryId(), workerId, res.errorCode());
            uncertain++;
          }
          case PERMANENT -> {
            repository.markDead(item.deliveryId(), workerId, res.errorCode());
            dead++;
          }
        }
        if (res.outcome() != SmtpMailClient.Outcome.SENT) {
          log.warn(
              "Subscriber Email delivery non-OK deliveryId={} outcome={} code={} attempt={}",
              item.deliveryId(),
              res.outcome(),
              res.errorCode(),
              item.attempts());
        }
      }
    }
    return new TelegramDispatchReport(
        reclaimed, claimed.size(), sent, retried, uncertain, dead, "OK");
  }

  public AdminNotificationSummaryView adminSummary(String rawState) {
    String stateFilter = null;
    if (rawState != null && !rawState.isBlank()) {
      String upper = rawState.trim().toUpperCase(Locale.ROOT);
      if (!VALID_STATES.contains(upper)) {
        throw new OperationException(400, "INVALID_DELIVERY_STATE");
      }
      stateFilter = upper;
    }
    SubscriptionRepository.SubscriptionCounts counts = repository.subscriptionCounts();
    List<AdminSubscriberView> subs =
        repository.listSubscriptions(50).stream()
            .map(s ->
                new AdminSubscriberView(
                    s.id(),
                    s.channel(),
                    maskDestination(s.channel(), s.destination()),
                    s.scopeMode(),
                    s.commonOnly(),
                    s.facultyCount(),
                    s.status(),
                    s.createdAt(),
                    s.activatedAt()))
            .toList();
    List<AdminDeliveryView> deliveries =
        repository.listDeliveries(stateFilter, 50).stream().map(this::toDeliveryView).toList();
    TelegramProperties tg = settings.telegram();
    MailProperties mail = settings.mail();
    return new AdminNotificationSummaryView(
        tg.botConfigured(),
        tg.botUsername(),
        mail.isConfigured(),
        mail.host(),
        tg.dispatcherEnabled(),
        counts.active(),
        counts.pendingVerify(),
        counts.unsubscribed(),
        repository.stats(),
        subs,
        deliveries);
  }

  public void adminRetryDelivery(UUID id, String actor) {
    int updated = repository.adminRetry(id, clock.instant());
    if (updated == 0) {
      throw new OperationException(409, "DELIVERY_NOT_RETRYABLE");
    }
    repository.recordAudit(actor, "SUBSCRIBER_DELIVERY_RETRY", id, "QUEUED_PENDING");
  }

  public void adminCancelDelivery(UUID id, String actor) {
    int updated = repository.adminCancel(id);
    if (updated == 0) {
      throw new OperationException(409, "DELIVERY_NOT_CANCELLABLE");
    }
    repository.recordAudit(actor, "SUBSCRIBER_DELIVERY_CANCEL", id, "CANCELLED");
  }

  public TelegramTestMessageResult sendAdminTestEmail(String rawAddress, String actor) {
    if (!settings.mail().isConfigured()) {
      repository.recordAudit(actor, "MAIL_TEST_MESSAGE", null, "MAIL_NOT_CONFIGURED");
      throw new OperationException(503, "MAIL_NOT_CONFIGURED");
    }
    String email = normalizeAndValidateDestination("EMAIL", rawAddress);
    SmtpMailClient.SendResult res =
        mailClient.sendPlainText(
            email,
            "[TEST] Kiểm tra kết nối Email — Bảng tin sự kiện",
            "Đây là thư kiểm tra kết nối SMTP từ trang quản trị Bảng tin sự kiện.\n"
                + "Thời điểm: "
                + clock.instant()
                + "\nKhông phải thông báo chính thức của trường.");
    boolean ok = res.outcome() == SmtpMailClient.Outcome.SENT;
    repository.recordAudit(actor, "MAIL_TEST_MESSAGE", null, ok ? "TEST_SENT" : res.errorCode());
    return new TelegramTestMessageResult(
        ok, res.outcome().name(), res.messageId(), res.errorCode());
  }

  public TelegramTestMessageResult sendAdminTestTelegram(String rawChatId, String actor) {
    if (!settings.telegram().botConfigured()) {
      repository.recordAudit(actor, "TELEGRAM_TEST_MESSAGE", null, "TELEGRAM_NOT_CONFIGURED");
      throw new OperationException(503, "TELEGRAM_NOT_CONFIGURED");
    }
    String chatId = normalizeAndValidateDestination("TELEGRAM", rawChatId);
    TelegramBotClient.SendResult res =
        telegramClient.sendMessageTo(
            chatId,
            "[TEST] Kiểm tra kết nối Bot Telegram — Bảng tin sự kiện.\n"
                + "Thời điểm: "
                + clock.instant()
                + "\nKhông phải thông báo chính thức của trường.");
    boolean ok = res.outcome() == TelegramBotClient.Outcome.SENT;
    repository.recordAudit(
        actor, "TELEGRAM_TEST_MESSAGE", null, ok ? "TEST_SENT" : res.errorCode());
    return new TelegramTestMessageResult(
        ok, res.outcome().name(), res.messageId(), res.errorCode());
  }

  private String formatTelegramVerificationMessage(String code, String scopeMode) {
    String scopeLabel = "DRL_ONLY".equals(scopeMode) ? "Chỉ thông báo +ĐRL" : "Toàn bộ thông báo";
    return "[Bảng tin sự kiện] Mã xác nhận đăng ký thông báo của bạn là: "
        + code
        + "\nMục đăng ký: "
        + scopeLabel
        + "\nMã có hiệu lực trong 15 phút. Nếu bạn không yêu cầu, hãy bỏ qua tin nhắn này.";
  }

  private String formatEmailUnsubscribeCodeBody(String code, String unsubLink) {
    return "Xin chào,\n\n"
        + "Bạn vừa yêu cầu HỦY nhận thông báo từ Bảng tin sự kiện.\n\n"
        + "Mã xác nhận hủy 6 số của bạn: "
        + code
        + "\nHoặc bấm trực tiếp liên kết sau để hủy ngay (mã có hiệu lực 15 phút):\n"
        + unsubLink
        + "\n\nNếu bạn không thực hiện yêu cầu này, hãy bỏ qua email này — đăng ký của bạn vẫn được giữ nguyên.";
  }

  private String formatEmailVerificationBody(String code, String verifyLink, String scopeMode) {
    String scopeLabel = "DRL_ONLY".equals(scopeMode) ? "Chỉ thông báo +ĐRL" : "Toàn bộ thông báo";
    return "Xin chào,\n\n"
        + "Bạn vừa đăng ký nhận thông báo từ Bảng tin sự kiện ("
        + scopeLabel
        + ").\n\n"
        + "Mã xác nhận 6 số của bạn: "
        + code
        + "\nHoặc bấm trực tiếp liên kết sau để xác nhận ngay (hiệu lực 15 phút):\n"
        + verifyLink
        + "\n\nNếu bạn không thực hiện yêu cầu này, vui lòng bỏ qua email này.";
  }

  private String formatTelegramAnnouncement(SubscriberDeliveryCandidate item) {
    TelegramOutboxCandidate asTelegram =
        new TelegramOutboxCandidate(
            item.deliveryId(),
            item.announcementId(),
            "subscriber",
            item.attempts(),
            item.sourceName(),
            item.title(),
            item.contentText(),
            item.contentState(),
            item.originalUrl(),
            item.publishedAt(),
            item.firstSeenAt(),
            item.publicationPrecision(),
            item.effectiveHasDrl());
    return TelegramMessageFormatter.formatAnnouncement(asTelegram)
        + "\nHủy nhận tin: "
        + buildPublicUrl("unsub", item.unsubscribeToken());
  }

  private String formatEmailSubject(SubscriberDeliveryCandidate item) {
    String prefix = Boolean.TRUE.equals(item.effectiveHasDrl()) ? "[+ĐRL] " : "";
    ContentState cs = parseContentState(item.contentState());
    String label = ExcerptBuilder.buildLabel(item.title(), item.contentText(), cs);
    if (label.length() > 90) {
      label = label.substring(0, 89).trim() + "…";
    }
    return prefix + "[" + item.sourceName() + "] " + label;
  }

  private String formatEmailAnnouncement(SubscriberDeliveryCandidate item) {
    TelegramOutboxCandidate asTelegram =
        new TelegramOutboxCandidate(
            item.deliveryId(),
            item.announcementId(),
            "subscriber",
            item.attempts(),
            item.sourceName(),
            item.title(),
            item.contentText(),
            item.contentState(),
            item.originalUrl(),
            item.publishedAt(),
            item.firstSeenAt(),
            item.publicationPrecision(),
            item.effectiveHasDrl());
    return TelegramMessageFormatter.formatAnnouncement(asTelegram)
        + "\n\n---\nBạn nhận được email này vì đã xác nhận đăng ký trên Bảng tin sự kiện.\n"
        + "Hủy đăng ký nhanh (1-click): "
        + buildPublicUrl("unsub", item.unsubscribeToken());
  }

  private String buildPublicUrl(String param, String rawToken) {
    return settings.mail().publicBaseUrl()
        + "/?"
        + param
        + "="
        + URLEncoder.encode(rawToken, StandardCharsets.UTF_8);
  }

  private AdminDeliveryView toDeliveryView(SubscriptionRepository.DeliveryRow row) {
    ContentState cs = parseContentState(row.contentState());
    String label = ExcerptBuilder.buildLabel(row.title(), row.contentText(), cs);
    return new AdminDeliveryView(
        row.id(),
        row.subscriptionId(),
        row.channel(),
        maskDestination(row.channel(), row.destination()),
        row.announcementId(),
        row.sourceName(),
        label,
        row.originalUrl(),
        row.triggerType(),
        row.state(),
        row.attempts(),
        row.createdAt(),
        row.nextAttemptAt(),
        row.providerMessageId(),
        row.sentAt(),
        row.lastErrorCode());
  }

  public static String maskDestination(String channel, String destination) {
    if (destination == null || destination.isBlank()) {
      return "***";
    }
    if ("EMAIL".equals(channel)) {
      int at = destination.indexOf('@');
      if (at <= 1) {
        return "***" + (at >= 0 ? destination.substring(at) : "");
      }
      int keep = Math.min(2, at);
      return destination.substring(0, keep) + "***" + destination.substring(at);
    }
    if (destination.length() <= 4) {
      return "***";
    }
    return "***" + destination.substring(destination.length() - 4);
  }

  private static String parseChannel(String raw) {
    if (raw == null) {
      throw new OperationException(400, "INVALID_CHANNEL");
    }
    String upper = raw.trim().toUpperCase(Locale.ROOT);
    if (!upper.equals("TELEGRAM") && !upper.equals("EMAIL")) {
      throw new OperationException(400, "INVALID_CHANNEL");
    }
    return upper;
  }

  private static String parseScopeMode(String raw) {
    if (raw == null) {
      throw new OperationException(400, "INVALID_SCOPE_MODE");
    }
    String upper = raw.trim().toUpperCase(Locale.ROOT);
    if (!upper.equals("ALL") && !upper.equals("DRL_ONLY")) {
      throw new OperationException(400, "INVALID_SCOPE_MODE");
    }
    return upper;
  }

  private static String normalizeAndValidateDestination(String channel, String raw) {
    if (raw == null || raw.isBlank()) {
      throw new OperationException(400, "INVALID_DESTINATION");
    }
    String trimmed = raw.trim();
    if ("TELEGRAM".equals(channel)) {
      if (!trimmed.matches("-?[0-9]{5,20}")) {
        throw new OperationException(400, "INVALID_TELEGRAM_CHAT_ID");
      }
      return trimmed;
    }
    String lower = trimmed.toLowerCase(Locale.ROOT);
    if (lower.length() > 254
        || lower.indexOf('\r') >= 0
        || lower.indexOf('\n') >= 0
        || !lower.matches("^[a-z0-9._%+-]{1,64}@[a-z0-9.-]{1,185}\\.[a-z]{2,24}$")) {
      throw new OperationException(400, "INVALID_EMAIL");
    }
    return lower;
  }

  public void resetRateLimitForTests() {
    synchronized (rateWindows) {
      rateWindows.clear();
    }
  }

  private void checkRateLimit(String key) {
    long now = System.nanoTime();
    synchronized (rateWindows) {
      rateWindows.entrySet().removeIf(e -> now - e.getValue().startedAt() > WINDOW_NANOS);
      RateWindow prev = rateWindows.get(key);
      if (prev == null && rateWindows.size() >= MAX_TRACKED_KEYS) {
        throw new OperationException(429, "SUBSCRIPTION_RATE_LIMITED");
      }
      RateWindow next =
          prev == null
              ? new RateWindow(now, 1)
              : new RateWindow(prev.startedAt(), prev.count() + 1);
      rateWindows.put(key, next);
      if (next.count() > MAX_REQUESTS_PER_WINDOW) {
        throw new OperationException(429, "SUBSCRIPTION_RATE_LIMITED");
      }
    }
  }

  private String generateSixDigitCode() {
    return String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
  }

  private String generateToken(int bytesLen) {
    byte[] bytes = new byte[bytesLen];
    random.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  private static String sha256Hex(String value) {
    try {
      MessageDigest md = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(md.digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException(ex);
    }
  }

  private static boolean constantTimeEquals(String a, String b) {
    return MessageDigest.isEqual(
        a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
  }

  private static ContentState parseContentState(String raw) {
    try {
      return ContentState.valueOf(raw);
    } catch (Exception ex) {
      return ContentState.UNAVAILABLE;
    }
  }
}
