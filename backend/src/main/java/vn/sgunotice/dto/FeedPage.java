package vn.sgunotice.dto;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

public record FeedPage(List<AnnouncementView> items, String nextCursor, Instant snapshotAt) {
  public FeedPage {
    items = List.copyOf(items);
    Objects.requireNonNull(snapshotAt);
  }
}
