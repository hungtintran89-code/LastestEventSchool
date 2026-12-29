package vn.sgunotice.dto;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record FeedbackReceipt(
    UUID id, FeedbackCategory category, FeedbackStatus status, Instant createdAt) {
  public FeedbackReceipt {
    Objects.requireNonNull(id);
    Objects.requireNonNull(category);
    Objects.requireNonNull(status);
    Objects.requireNonNull(createdAt);
  }
}
