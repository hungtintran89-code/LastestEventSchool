package vn.sgunotice.dto;

import java.util.*;

public record SyncReport(
    UUID runId,
    UUID sourceId,
    String status,
    int received,
    int inserted,
    int revised,
    List<String> warningCodes,
    String errorCode,
    boolean needsRecovery) {
  public SyncReport {
    warningCodes = List.copyOf(warningCodes);
  }
}
