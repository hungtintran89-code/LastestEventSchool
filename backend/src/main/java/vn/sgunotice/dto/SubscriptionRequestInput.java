package vn.sgunotice.dto;

import java.util.List;
import java.util.UUID;

public record SubscriptionRequestInput(
    String channel,
    String destination,
    String scopeMode,
    List<UUID> facultyIds,
    boolean commonOnly,
    String website) {}
