package vn.sgunotice.config;

import java.util.concurrent.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.scheduling.annotation.*;
import vn.sgunotice.service.*;

@Configuration
@Profile("!foundation")
@EnableScheduling
@ConditionalOnProperty(name = "app.sync.enabled", havingValue = "true")
public class SyncScheduler {
  private final SyncService sync;
  private final ExecutorService workers =
      Executors.newFixedThreadPool(2, Thread.ofVirtual().name("source-sync-", 0).factory());
  private final Semaphore queued = new Semaphore(2);

  public SyncScheduler(SyncService sync) {
    this.sync = sync;
  }

  @Scheduled(fixedDelay = 60000, initialDelay = 15000)
  public void sweep() {
    try {
      for (var id : sync.due()) {
        if (!queued.tryAcquire()) break;
        try {
          workers.submit(() -> {
            try {
              sync.run(id, true);
            } catch (RuntimeException e) {
              org.slf4j.LoggerFactory.getLogger(SyncScheduler.class)
                  .warn(
                      "Source sync attempt deferred for {}; type={}",
                      id,
                      e.getClass().getSimpleName());
            } finally {
              queued.release();
            }
          });
        } catch (RejectedExecutionException e) {
          queued.release();
          break;
        }
      }
    } catch (RuntimeException e) {
      org.slf4j.LoggerFactory.getLogger(SyncScheduler.class)
          .warn("Sync due-source lookup unavailable; retry next sweep");
    }
  }

  @jakarta.annotation.PreDestroy
  public void close() {
    workers.shutdown();
    try {
      if (!workers.awaitTermination(25, TimeUnit.SECONDS)) workers.shutdownNow();
    } catch (InterruptedException e) {
      workers.shutdownNow();
      Thread.currentThread().interrupt();
    }
  }
}
