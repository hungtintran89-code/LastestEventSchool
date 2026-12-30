package vn.sgunotice.dto;

import java.time.Instant;
import java.util.UUID;

public record AdminSubscriberView(
    UUID id,
    String channel,
    String maskedDestination,
    String scopeMode,
    boolean commonOnly,
    int facultyCount,
    String status,
    Instant createdAt,
    Instant activatedAt) {}
