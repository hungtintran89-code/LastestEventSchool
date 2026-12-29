package vn.sgunotice.dto;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record AdminFeedbackView(
    UUID id,
    FeedbackCategory category,
    String message,
    String contact,
    FeedbackStatus status,
    Instant createdAt) {
  public AdminFeedbackView {
    Objects.requireNonNull(id);
    Objects.requireNonNull(category);
    Objects.requireNonNull(message);
    Objects.requireNonNull(status);
    Objects.requireNonNull(createdAt);
  }
}
