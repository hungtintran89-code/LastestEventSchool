package vn.sgunotice.service;

import java.time.Clock;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.*;
import vn.sgunotice.crawler.model.ContentState;
import vn.sgunotice.dto.DrlReviewView;
import vn.sgunotice.repository.DrlRepository;
import vn.sgunotice.repository.SubscriptionRepository;

@Service
@Profile("!foundation")
public class DrlService {
  public record ReviewInput(
      Boolean hasDrl, String note, String contentHash, Long version, boolean automatic) {}

  public record ReviewPage(List<DrlReviewView> items, Integer nextOffset) {}

  private final DrlRepository repository;
  private final PublicReadCache cache;
  private final SubscriptionRepository subscriptions;
  private final SubscriptionNotificationService notificationDispatcher;
  private final GeminiDrlAiClient aiClient;
  private final Clock clock;

  public DrlService(DrlRepository repository, PublicReadCache cache) {
    this(repository, cache, null, null, null, Clock.systemUTC());
  }

  public DrlService(
      DrlRepository repository,
      PublicReadCache cache,
      SubscriptionRepository subscriptions,
      Clock clock) {
    this(repository, cache, subscriptions, null, null, clock);
  }

  @Autowired
  public DrlService(
      DrlRepository repository,
      PublicReadCache cache,
      SubscriptionRepository subscriptions,
      SubscriptionNotificationService notificationDispatcher,
      GeminiDrlAiClient aiClient,
      Clock clock) {
    this.repository = repository;
    this.cache = cache;
    this.subscriptions = subscriptions;
    this.notificationDispatcher = notificationDispatcher;
    this.aiClient = aiClient;
    this.clock = clock;
  }

  @Transactional
  public int processBatch() {
    String version = aiClient != null ? aiClient.effectiveRuleVersion() : DrlClassifier.VERSION;
    var rows = repository.candidates(version);
    boolean enqueued = false;
    for (var row : rows) {
      UUID id = (UUID) row.get("id");
      if ("ADMIN".equals(row.get("drl_method"))) repository.manualNeedsReview(id);
      else if (automatic(row)) enqueued = true;
    }
    if (!rows.isEmpty()) afterCommit(enqueued);
    return rows.size();
  }

  @Transactional(readOnly = true)
  public ReviewPage list(String status, int offset) {
    if (!Set.of("ALL", "PENDING", "REVIEW", "CLASSIFIED").contains(status)
        || offset < 0
        || offset > 100000) throw new OperationException(400, "INVALID_DRL_QUERY");
    var rows = repository.list(status, offset);
    return new ReviewPage(
        rows.size() > 20 ? rows.subList(0, 20) : rows, rows.size() > 20 ? offset + 20 : null);
  }

  @Transactional
  public void review(UUID id, ReviewInput input, String actor) {
    if (input == null
        || input.version() == null
        || input.contentHash() == null
        || !input.contentHash().matches("[a-f0-9]{64}"))
      throw new OperationException(400, "INVALID_DRL_REVIEW");
    if (!input.automatic()
        && (input.hasDrl() == null
            || input.note() == null
            || input.note().strip().length() < 5
            || input.note().length() > 2000
            || input.note().indexOf('\0') >= 0))
      throw new OperationException(400, "INVALID_DRL_REVIEW");
    var row = repository.lock(id);
    if (row == null) throw new OperationException(404, "ANNOUNCEMENT_NOT_FOUND");
    if (((Number) row.get("drl_version")).longValue() != input.version()
        || !row.get("content_hash").equals(input.contentHash()))
      throw new OperationException(409, "STALE_DRL_REVIEW");
    boolean enqueued = false;
    if (input.automatic()) enqueued = automatic(row);
    else {
      repository.save(
          id,
          input.hasDrl(),
          "CLASSIFIED",
          "ADMIN",
          "ADMIN_DECISION",
          input.note().strip(),
          null,
          input.contentHash());
      if (Boolean.TRUE.equals(input.hasDrl())
          && subscriptions != null
          && subscriptions.enqueueForConfirmedDrl(id, clock.instant()) > 0) {
        enqueued = true;
      }
    }
    repository.audit(
        actor, id, input.automatic() ? "RESET_AUTOMATIC" : input.hasDrl() ? "HAS_DRL" : "NO_DRL");
    afterCommit(enqueued);
  }

  private boolean automatic(Map<String, Object> row) {
    String title = (String) row.get("title");
    String content = (String) row.get("content_text");
    ContentState state = ContentState.valueOf((String) row.get("content_state"));
    var decision = DrlClassifier.classify(title, content, state);
    if (decision.aiCandidate() && aiClient != null && aiClient.isConfigured()) {
      decision = aiClient.classifyGrayZone(title, content).orElse(decision);
    }
    String ruleVersion = aiClient != null ? aiClient.effectiveRuleVersion() : DrlClassifier.VERSION;
    UUID announcementId = (UUID) row.get("id");
    repository.save(
        announcementId,
        decision.hasDrl(),
        decision.status(),
        "RULES",
        decision.reason(),
        decision.evidence(),
        ruleVersion,
        (String) row.get("content_hash"));
    return Boolean.TRUE.equals(decision.hasDrl())
        && subscriptions != null
        && subscriptions.enqueueForConfirmedDrl(announcementId, clock.instant()) > 0;
  }

  private void afterCommit(boolean triggerDispatch) {
    TransactionSynchronizationManager.registerSynchronization(
        new TransactionSynchronization() {
          @Override
          public void afterCommit() {
            cache.invalidate();
            if (triggerDispatch && notificationDispatcher != null) {
              notificationDispatcher.triggerAsyncDispatch();
            }
          }
        });
  }
}
