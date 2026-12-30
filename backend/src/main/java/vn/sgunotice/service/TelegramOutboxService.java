package vn.sgunotice.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import vn.sgunotice.config.AppProperties;
import vn.sgunotice.config.TelegramProperties;
import vn.sgunotice.crawler.model.ContentState;
import vn.sgunotice.dto.*;
import vn.sgunotice.repository.TelegramOutboxRepository;

/** Durable Telegram outbox orchestration, retry/uncertain handling, and admin controls. */
@Service
@Profile("!foundation")
public class TelegramOutboxService {
  private static final Logger log = LoggerFactory.getLogger(TelegramOutboxService.class);
  private static final Set<String> VALID_STATES =
      Set.of("PENDING", "PROCESSING", "RETRY", "SENT", "UNCERTAIN", "DEAD", "CANCELLED");

  private final TelegramOutboxRepository repository;
  private final TelegramBotClient client;
  private final TelegramProperties props;
  private final AppProperties appProperties;
  private final Clock clock;
  private final String workerId = "telegram-worker-" + UUID.randomUUID().toString().substring(0, 8);

  public TelegramOutboxService(
      TelegramOutboxRepository repository,
      TelegramBotClient client,
      TelegramProperties props,
      AppProperties appProperties,
      Clock clock) {
    this.repository = repository;
    this.client = client;
    this.props = props;
    this.appProperties = appProperties;
    this.clock = clock;
  }

  public TelegramAdminStatusView adminStatus() {
    var policyRow = repository.findPolicy(props.targetKey());
    var pub = appProperties.publicConfig();
    TelegramPolicyView policy =
        new TelegramPolicyView(
            props.targetKey(),
            policyRow.map(TelegramOutboxRepository.PolicyRow::enabled).orElse(false),
            policyRow.map(TelegramOutboxRepository.PolicyRow::activateFrom).orElse(null),
            props.dispatcherEnabled(),
            props.botToken() != null,
            props.chatId() != null,
            pub.telegramEnabled(),
            pub.telegramChannelUrl());
    return new TelegramAdminStatusView(policy, repository.stats());
  }

  public TelegramPolicyView updatePolicy(boolean enabled, Instant activateFrom, String actor) {
    Instant effectiveCutoff = activateFrom;
    if (enabled && effectiveCutoff == null) {
      effectiveCutoff = clock.instant();
    }
    var saved = repository.upsertPolicy(props.targetKey(), enabled, effectiveCutoff);
    repository.recordAudit(
        actor, "UPDATE_TELEGRAM_POLICY", null, enabled ? "POLICY_ENABLED" : "POLICY_DISABLED");
    var pub = appProperties.publicConfig();
    return new TelegramPolicyView(
        saved.targetKey(),
        saved.enabled(),
        saved.activateFrom(),
        props.dispatcherEnabled(),
        props.botToken() != null,
        props.chatId() != null,
        pub.telegramEnabled(),
        pub.telegramChannelUrl());
  }

  public List<TelegramOutboxItemView> listOutbox(String stateFilter) {
    String normalized = null;
    if (stateFilter != null && !stateFilter.isBlank()) {
      normalized = stateFilter.trim().toUpperCase();
      if (!VALID_STATES.contains(normalized)) {
        throw new OperationException(400, "INVALID_OUTBOX_STATE");
      }
    }
    return repository.listOutbox(normalized, 100).stream().map(this::toView).toList();
  }

  public TelegramOutboxItemView retryOutboxItem(UUID id, String actor) {
    int updated = repository.adminRetry(id, clock.instant());
    if (updated == 0) {
      throw new OperationException(409, "OUTBOX_RETRY_NOT_ALLOWED");
    }
    repository.recordAudit(actor, "RETRY_TELEGRAM_OUTBOX", id, "REQUEUED");
    return repository
        .findOutboxById(id)
        .map(this::toView)
        .orElseThrow(() -> new OperationException(404, "OUTBOX_NOT_FOUND"));
  }

  public TelegramOutboxItemView cancelOutboxItem(UUID id, String actor) {
    int updated = repository.adminCancel(id);
    if (updated == 0) {
      throw new OperationException(409, "OUTBOX_CANCEL_NOT_ALLOWED");
    }
    repository.recordAudit(actor, "CANCEL_TELEGRAM_OUTBOX", id, "CANCELLED");
    return repository
        .findOutboxById(id)
        .map(this::toView)
        .orElseThrow(() -> new OperationException(404, "OUTBOX_NOT_FOUND"));
  }

  public TelegramTestMessageResult sendTestMessage(String actor) {
    if (!props.credentialsConfigured()) {
      repository.recordAudit(actor, "TELEGRAM_TEST_MESSAGE", null, "TELEGRAM_NOT_CONFIGURED");
      throw new OperationException(503, "TELEGRAM_NOT_CONFIGURED");
    }
    TelegramBotClient.SendResult result =
        client.sendMessage(TelegramMessageFormatter.formatTestMessage(clock.instant()));
    boolean ok = result.outcome() == TelegramBotClient.Outcome.SENT;
    String code = ok ? "TEST_SENT" : result.errorCode();
    repository.recordAudit(actor, "TELEGRAM_TEST_MESSAGE", null, code);
    return new TelegramTestMessageResult(
        ok, result.outcome().name(), result.messageId(), result.errorCode());
  }

  /** Reclaims expired leases to UNCERTAIN and processes one bounded batch of due outbox entries. */
  public TelegramDispatchReport dispatchBatch() {
    Instant now = clock.instant();
    int reclaimed = repository.reclaimExpiredLeases(now);
    if (!props.credentialsConfigured()) {
      return new TelegramDispatchReport(
          reclaimed, 0, 0, 0, 0, 0, "TELEGRAM_CREDENTIALS_NOT_CONFIGURED");
    }
    List<TelegramOutboxCandidate> claimed =
        repository.claimDue(workerId, now, now.plus(props.leaseDuration()), props.batchSize());
    int sent = 0, retried = 0, uncertain = 0, dead = 0;
    for (TelegramOutboxCandidate item : claimed) {
      String text = TelegramMessageFormatter.formatAnnouncement(item);
      TelegramBotClient.SendResult res = client.sendMessage(text);
      Instant finishTime = clock.instant();
      switch (res.outcome()) {
        case SENT -> {
          repository.markSent(item.outboxId(), workerId, res.messageId(), finishTime);
          sent++;
        }
        case RATE_LIMITED -> {
          if (item.attempts() >= props.maxAttempts()) {
            repository.markDead(item.outboxId(), workerId, res.errorCode());
            dead++;
          } else {
            repository.markRetry(
                item.outboxId(),
                workerId,
                finishTime.plusSeconds(res.retryAfterSeconds()),
                res.errorCode());
            retried++;
          }
        }
        case RETRYABLE -> {
          if (item.attempts() >= props.maxAttempts()) {
            repository.markDead(item.outboxId(), workerId, res.errorCode());
            dead++;
          } else {
            long delaySec = Math.min(3600, 30L << Math.min(item.attempts() - 1, 6));
            repository.markRetry(
                item.outboxId(),
                workerId,
                finishTime.plus(Duration.ofSeconds(delaySec)),
                res.errorCode());
            retried++;
          }
        }
        case UNCERTAIN -> {
          repository.markUncertain(item.outboxId(), workerId, res.errorCode());
          uncertain++;
        }
        case PERMANENT -> {
          repository.markDead(item.outboxId(), workerId, res.errorCode());
          dead++;
        }
      }
      if (res.outcome() != TelegramBotClient.Outcome.SENT) {
        log.warn(
            "Telegram delivery non-OK for outboxId={} outcome={} code={} attempt={}",
            item.outboxId(),
            res.outcome(),
            res.errorCode(),
            item.attempts());
      }
    }
    return new TelegramDispatchReport(
        reclaimed, claimed.size(), sent, retried, uncertain, dead, "OK");
  }

  private TelegramOutboxItemView toView(TelegramOutboxRepository.OutboxRow row) {
    ContentState state;
    try {
      state = ContentState.valueOf(row.contentState());
    } catch (Exception ex) {
      state = ContentState.UNAVAILABLE;
    }
    String label = ExcerptBuilder.buildLabel(row.title(), row.contentText(), state);
    return new TelegramOutboxItemView(
        row.id(),
        row.announcementId(),
        row.sourceName(),
        label,
        row.originalUrl(),
        row.publishedAt(),
        row.targetKey(),
        row.state(),
        row.attempts(),
        row.createdAt(),
        row.nextAttemptAt(),
        row.messageId(),
        row.sentAt(),
        row.lastErrorCode());
  }
}
