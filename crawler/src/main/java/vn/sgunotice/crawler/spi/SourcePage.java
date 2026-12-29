package vn.sgunotice.crawler.spi;

import java.util.List;
import java.util.Objects;
import vn.sgunotice.crawler.model.SourcePost;

/** END_REPORTED only describes the response; it does not certify source coverage. */
public record SourcePage(
    List<SourcePost> posts, String nextCursor, Boundary boundary, List<String> warningCodes) {
  public enum Boundary {
    MORE,
    END_REPORTED,
    UNKNOWN
  }

  public SourcePage {
    posts = List.copyOf(posts);
    warningCodes = List.copyOf(warningCodes);
    Objects.requireNonNull(boundary);
    if (warningCodes.stream().anyMatch(code -> !code.matches("[A-Z0-9_]{1,64}")))
      throw new IllegalArgumentException("Expected safe warning codes");
    if (nextCursor != null && nextCursor.isBlank())
      throw new IllegalArgumentException("Empty cursor");
    if (boundary == Boundary.MORE && nextCursor == null)
      throw new IllegalArgumentException("MORE requires cursor");
    if (boundary == Boundary.END_REPORTED && nextCursor != null)
      throw new IllegalArgumentException("END_REPORTED cannot have cursor");
  }
}
