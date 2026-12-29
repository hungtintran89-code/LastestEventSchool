package vn.sgunotice.dto;

import java.time.Instant;
import java.util.Objects;

/** Safe summary of an archive import run (dry-run or persisted). */
public record ImportReport(
    boolean dryRun,
    int sourcesReceived,
    int sourcesInserted,
    int sourcesUpdated,
    int postsReceived,
    int postsInserted,
    int postsRevised,
    int postsUnchanged,
    int captionsPreserved,
    int outboxRowsCreated,
    Instant executedAt) {
  public ImportReport {
    Objects.requireNonNull(executedAt);
    if (outboxRowsCreated != 0) {
      throw new IllegalArgumentException(
          "Archive import must never create notification outbox rows");
    }
  }
}
