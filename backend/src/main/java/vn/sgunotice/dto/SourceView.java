package vn.sgunotice.dto;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import vn.sgunotice.crawler.model.SourceKind;

public record SourceView(
    UUID id,
    String name,
    SourceKind kind,
    URI url,
    Status status,
    boolean stale,
    Instant lastAttemptAt,
    Instant lastSuccessAt,
    List<String> warningCodes) {
  public enum Status {
    NEVER_FETCHED,
    OK,
    WARNING,
    ERROR,
    DISABLED
  }

  public SourceView {
    warningCodes = List.copyOf(warningCodes);
    if (warningCodes.stream().anyMatch(code -> !code.matches("[A-Z0-9_]{1,64}")))
      throw new IllegalArgumentException("Expected safe warning codes");
  }
}
