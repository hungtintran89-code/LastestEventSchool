package vn.sgunotice.dto;

import java.time.Instant;
import java.util.UUID;

public record SubscriptionReceiptView(
    UUID subscriptionId,
    String channel,
    String maskedDestination,
    String scopeMode,
    boolean commonOnly,
    String status,
    Instant expiresAt) {}
