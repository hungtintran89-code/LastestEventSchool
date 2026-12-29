package vn.sgunotice.dto;

import java.time.Instant;
import java.util.UUID;

public record SubscriberDeliveryCandidate(
    UUID deliveryId,
    UUID subscriptionId,
    UUID announcementId,
    String channel,
    String destination,
    String unsubscribeToken,
    String scopeMode,
    String triggerType,
    int attempts,
    String sourceName,
    String title,
    String contentText,
    String contentState,
    String originalUrl,
    Instant publishedAt,
    Instant firstSeenAt,
    String publicationPrecision,
    Boolean effectiveHasDrl) {}
