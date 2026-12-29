package vn.sgunotice.service;

import java.time.*;
import java.util.*;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;
import vn.sgunotice.config.SyncProperties;
import vn.sgunotice.crawler.model.SourcePost;
import vn.sgunotice.crawler.spi.*;
import vn.sgunotice.dto.*;
import vn.sgunotice.repository.*;

@Service
@Profile("!foundation")
public class SyncService {
  public record Scan(
      ScanProgress progress,
      List<String> cursors,
      List<String> warnings,
      boolean terminal,
      String reason) {
    public Scan {
      cursors = List.copyOf(cursors);
      warnings = List.copyOf(warnings);
    }

    static Scan empty() {
      return new Scan(ScanProgress.empty(), List.of(), List.of(), false, null);
    }
  }

  private final SyncStore store;
  private final SyncDataRepository data;
  private final SourceGateway gateway;
  private final SyncSpool spool;
  private final SyncProperties props;
  private final Clock clock;
  private final JsonMapper json;
  private final PublicReadCache cache;
  private final Semaphore slots = new Semaphore(2);
  private final AtomicBoolean stopping = new AtomicBoolean();

  public SyncService(
      SyncStore store,
      SyncDataRepository data,
      SourceGateway gateway,
      SyncSpool spool,
      SyncProperties props,
      Clock clock,
      JsonMapper json,
      PublicReadCache cache) {
    this.store = store;
    this.data = data;
    this.gateway = gateway;
    this.spool = spool;
    this.props = props;
    this.clock = clock;
    this.json = json;
    this.cache = cache;
  }

  @jakarta.annotation.PreDestroy
  void stop() {
    stopping.set(true);
  }

  public List<UUID> due() {
    return store.due(clock.instant());
  }

  public SyncReport run(UUID sourceId, boolean scheduled) {
    if (stopping.get() || !slots.tryAcquire())
      throw new OperationException(409, "SYNC_CAPACITY_BUSY");
    try (var session = store.acquire(sourceId)) {
      if (session == null) throw new OperationException(409, "SOURCE_BUSY");
      SourceConfiguration source = SyncStore.source(session.jdbc(), sourceId);
      if (source == null) throw new OperationException(404, "SOURCE_NOT_FOUND");
      if (!source.enabled() || source.validatedAt() == null)
        throw new OperationException(409, "SOURCE_NOT_ENABLED");
      SyncCheckpoint cp = data.checkpoint(session.jdbc(), sourceId);
      if (clock.instant().isBefore(cp.nextAttemptAt())) {
        // A manual retry may skip a normal schedule interval, but never bypass failure backoff.
        if (scheduled || cp.failures() > 0) throw new OperationException(409, "SOURCE_COOLDOWN");
      }
      for (var pending : spool.pending(sourceId)) {
        apply(session, source, pending);
        spool.remove(pending);
        cache.invalidate();
      }
      cp = data.checkpoint(session.jdbc(), sourceId);
      final SyncCheckpoint previous = cp;
      UUID run =
          session.transaction(j ->
              data.begin(
                  j, sourceId, clock.instant(), previous.cycleId() != null, previous.cycleId()));
      UUID cycle = cp.cycleId() == null ? run : cp.cycleId();
      if (cp.cycleId() != null
          && (cp.cursorExpiresAt() == null || !clock.instant().isBefore(cp.cursorExpiresAt()))) {
        session.transaction(j -> {
          data.resetScan(j, sourceId, cycle, clock.instant());
          return null;
        });
      }
      cp = data.checkpoint(session.jdbc(), sourceId);
      Scan scan = readScan(cp.scanJson());
      String error = null;
      boolean blocked = false, success = scan.terminal();
      long deadline = System.nanoTime() + props.maxDuration().toNanos();
      try {
        if (!success)
          try (var client = gateway.open(source)) {
            for (int batch = 0; batch < props.maxBatches(); batch++) {
              if (stopping.get() || Thread.currentThread().isInterrupted()) {
                error = "WORKER_STOPPING";
                break;
              }
              if (System.nanoTime() >= deadline) {
                error = "BUDGET_EXHAUSTED";
                break;
              }
              cp = data.checkpoint(session.jdbc(), sourceId);
              SourcePage page = client.fetch(cp.cursor());
              validatePage(page);
              var pending =
                  spool.write(
                      new SyncSpool.Batch(
                          1,
                          UUID.randomUUID(),
                          sourceId,
                          cycle,
                          run,
                          SyncSpool.identity(source),
                          cp.cursor(),
                          clock.instant(),
                          page));
              apply(session, source, pending);
              spool.remove(pending);
              cache.invalidate();
              cp = data.checkpoint(session.jdbc(), sourceId);
              scan = readScan(cp.scanJson());
              if (scan.terminal()) {
                success = true;
                break;
              }
              if (scan.reason() != null) {
                error = scan.reason();
                break;
              }
            }
          }
        if (!success && error == null) error = "BUDGET_EXHAUSTED";
      } catch (SourceAccessException e) {
        error = e.code().name();
        blocked = Set.of("AUTH_REQUIRED", "BLOCKED", "RATE_LIMITED").contains(error);
        if (e.code() == SourceAccessException.Code.INVALID_RESPONSE)
          session.transaction(j -> {
            data.expireCursor(j, sourceId);
            return null;
          });
      } catch (OperationException e) {
        error = e.code();
      }
      // Storage exceptions intentionally propagate: leave RUNNING + durable spool for recovery.
      scan = readScan(data.checkpoint(session.jdbc(), sourceId).scanJson());
      Set<String> warnings = new LinkedHashSet<>(scan.warnings());
      warnings.add("WINDOW_ONLY");
      if (scan.progress().uncertain()) warnings.add("ORDER_UNCERTAIN");
      if (!success) warnings.add("RECOVERY_REQUIRED");
      Instant now = clock.instant();
      long delay = blocked ? 21600 : Math.min(3600, 60L << Math.min(previous.failures(), 6));
      Instant next = now.plus(success ? props.interval() : Duration.ofSeconds(delay));
      boolean complete = success, isBlocked = blocked;
      String finalError = error;
      session.transaction(j -> {
        data.finish(
            j,
            sourceId,
            run,
            cycle,
            complete,
            isBlocked,
            finalError,
            new ArrayList<>(warnings),
            now,
            next);
        return null;
      });
      cache.invalidate();
      return data.report(session.jdbc(), run, sourceId);
    } finally {
      slots.release();
    }
  }

  private void apply(
      SyncStore.Session session, SourceConfiguration source, SyncSpool.Pending pending) {
    var b = pending.batch();
    if (data.processed(session.jdbc(), b.id())) return;
    if (!SyncSpool.identity(source).equals(b.identity()))
      throw new OperationException(409, "SPOOL_SOURCE_MISMATCH");
    validatePage(b.page());
    session.transaction(j -> {
      if (data.processed(j, b.id())) return null;
      var cp = data.checkpoint(j, source.id());
      if (!b.cycleId().equals(cp.cycleId()) || !Objects.equals(cp.cursor(), b.beforeCursor()))
        throw new OperationException(409, "SPOOL_CHECKPOINT_MISMATCH");
      Scan old = readScan(cp.scanJson());
      ScanProgress progress = old.progress();
      Set<String> warnings = new LinkedHashSet<>(old.warnings());
      warnings.addAll(b.page().warningCodes());
      int inserted = 0, revised = 0;
      for (SourcePost p : b.page().posts()) {
        Boolean known = data.visit(j, b.cycleId(), p.externalId());
        if (known != null) progress = progress.accept(known, p.publishedAt());
        var stored = data.find(j, source.id(), p.externalId());
        var merged = ObservationMerge.merge(stored, p);
        boolean revision = stored != null && ObservationMerge.semanticChange(stored.post(), merged);
        data.save(
            j,
            source.id(),
            stored,
            merged,
            ObservationMerge.hash(merged),
            revision,
            b.receivedAt());
        if (stored == null) inserted++;
        else if (revision) revised++;
      }
      List<String> cursors = new ArrayList<>(old.cursors());
      String next = b.page().nextCursor();
      String reason = null;
      if (next != null) {
        if (cursors.contains(next) || Objects.equals(next, b.beforeCursor()))
          reason = "CURSOR_LOOP";
        else cursors.add(next);
      }
      if (cursors.size() > 400) reason = "RECOVERY_DEPTH_LIMIT";
      boolean terminal =
          reason == null
              && (progress.canStop()
                  || (!cp.bootstrapped() && progress.total() >= props.initialTarget())
                  || b.page().boundary() == SourcePage.Boundary.END_REPORTED);
      if (b.page().posts().isEmpty() && !cp.bootstrapped()) {
        terminal = false;
        reason = "EMPTY_SOURCE_WINDOW";
      }
      if (b.page().boundary() == SourcePage.Boundary.UNKNOWN) {
        terminal = false;
        reason = "BOUNDARY_UNKNOWN";
      }
      if (next == null && !terminal && reason == null) reason = "BOUNDARY_UNKNOWN";
      Scan scan = new Scan(progress, cursors, new ArrayList<>(warnings), terminal, reason);
      data.commitBatch(
          j,
          b.id(),
          source.id(),
          b.cycleId(),
          reason == null ? next : null,
          reason == null ? clock.instant().plus(props.cursorTtl()) : null,
          json.writeValueAsString(scan),
          clock.instant(),
          b.runId(),
          b.page().posts().size(),
          inserted,
          revised,
          new ArrayList<>(warnings));
      return null;
    });
  }

  private Scan readScan(String raw) {
    return raw == null || raw.equals("{}") ? Scan.empty() : json.readValue(raw, Scan.class);
  }

  private static void validatePage(SourcePage page) {
    if (page == null
        || page.posts().size() > 200
        || page.nextCursor() != null && page.nextCursor().length() > 8192)
      throw new OperationException(422, "INVALID_SOURCE_BATCH");
    for (var p : page.posts())
      if (p.content().length() > 200000
          || p.content().indexOf('\0') >= 0
          || p.title() != null && (p.title().length() > 2000 || p.title().indexOf('\0') >= 0)
          || p.originalUrl().toString().length() > 2048
          || p.media().size() > 100) throw new OperationException(422, "INVALID_SOURCE_POST");
  }
}
