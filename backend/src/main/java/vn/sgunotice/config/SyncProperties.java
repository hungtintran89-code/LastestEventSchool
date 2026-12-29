package vn.sgunotice.config;

import java.nio.file.Path;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.sync")
public record SyncProperties(
    boolean enabled,
    String spoolDir,
    int maxBatches,
    int maxHttpRequests,
    int initialTarget,
    Duration maxDuration,
    Duration interval,
    Duration cursorTtl,
    long maxSpoolBytes,
    String facebookDocumentId) {
  public SyncProperties {
    maxBatches = maxBatches == 0 ? 6 : maxBatches;
    maxHttpRequests = maxHttpRequests == 0 ? 20 : maxHttpRequests;
    initialTarget = initialTarget == 0 ? 10 : initialTarget;
    maxDuration = maxDuration == null ? Duration.ofMinutes(2) : maxDuration;
    interval = interval == null ? Duration.ofHours(1) : interval;
    cursorTtl = cursorTtl == null ? Duration.ofMinutes(30) : cursorTtl;
    maxSpoolBytes = maxSpoolBytes == 0 ? 134217728L : maxSpoolBytes;
    facebookDocumentId = facebookDocumentId == null ? "28591463417151325" : facebookDocumentId;
    if (maxBatches < 1
        || maxBatches > 20
        || maxHttpRequests < 1
        || maxHttpRequests > 20
        || initialTarget < 10
        || initialTarget > 30
        || maxDuration.toMillis() < 100
        || maxDuration.compareTo(Duration.ofMinutes(10)) > 0
        || interval.compareTo(Duration.ofMinutes(5)) < 0
        || interval.compareTo(Duration.ofDays(1)) > 0
        || cursorTtl.compareTo(Duration.ofMinutes(1)) < 0
        || cursorTtl.compareTo(Duration.ofHours(6)) > 0
        || maxSpoolBytes < 1048576
        || maxSpoolBytes > 1073741824
        || !facebookDocumentId.matches("[1-9][0-9]{5,49}"))
      throw new IllegalArgumentException("Invalid sync configuration");
    if (enabled && (spoolDir == null || spoolDir.isBlank()))
      throw new IllegalArgumentException("Worker requires explicit spool directory");
    if (spoolDir != null && !spoolDir.isBlank() && !Path.of(spoolDir).isAbsolute())
      throw new IllegalArgumentException("Spool directory must be absolute");
  }
}
