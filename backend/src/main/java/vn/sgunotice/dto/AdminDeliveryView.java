package vn.sgunotice.dto;

import java.time.Instant;
import java.util.UUID;

public record AdminDeliveryView(
    UUID id,
    UUID subscriptionId,
    String channel,
    String maskedDestination,
    UUID announcementId,
    String sourceName,
    String label,
    String originalUrl,
    String triggerType,
    String state,
    int attempts,
    Instant createdAt,
    Instant nextAttemptAt,
    String providerMessageId,
    Instant sentAt,
    String lastErrorCode) {}
