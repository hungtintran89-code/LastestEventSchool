package vn.sgunotice.dto;

import java.time.Instant;
import java.util.UUID;

public record TelegramOutboxItemView(
    UUID id,
    UUID announcementId,
    String sourceName,
    String label,
    String originalUrl,
    Instant publishedAt,
    String targetKey,
    String state,
    int attempts,
    Instant createdAt,
    Instant nextAttemptAt,
    String messageId,
    Instant sentAt,
    String lastErrorCode) {}
