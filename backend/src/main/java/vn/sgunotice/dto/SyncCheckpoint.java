package vn.sgunotice.dto;

import java.time.Instant;
import java.util.UUID;

public record SyncCheckpoint(
    UUID cycleId,
    boolean bootstrapped,
    String cursor,
    Instant cursorExpiresAt,
    String scanJson,
    int failures,
    Instant nextAttemptAt) {}
