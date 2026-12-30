package vn.sgunotice.dto;

import java.util.List;
import java.util.UUID;

public record SubscriptionRequestInput(
    String channel,
    String destination,
    String scopeMode,
    List<UUID> facultyIds,
    boolean commonOnly,
    Boolean includeCommon,
    String website) {
  public SubscriptionRequestInput(
      String channel,
      String destination,
      String scopeMode,
      List<UUID> facultyIds,
      boolean commonOnly,
      String website) {
    this(channel, destination, scopeMode, facultyIds, commonOnly, Boolean.TRUE, website);
  }

  public boolean effectiveIncludeCommon() {
    return !Boolean.FALSE.equals(includeCommon);
  }
}
