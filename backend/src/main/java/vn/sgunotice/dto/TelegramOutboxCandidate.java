package vn.sgunotice.dto;

import java.time.Instant;
import java.util.UUID;

public record TelegramOutboxCandidate(
    UUID outboxId,
    UUID announcementId,
    String targetKey,
    int attempts,
    String sourceName,
    String title,
    String contentText,
    String contentState,
    String originalUrl,
    Instant publishedAt,
    Instant firstSeenAt,
    String publicationPrecision,
    Boolean hasDrl) {}
