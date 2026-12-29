package vn.sgunotice.dto;

import java.net.URI;
import java.util.Objects;
import vn.sgunotice.crawler.model.SourcePost;

/** RFC 9457 safe problem payload matching contracts/openapi/v1.json#/components/schemas/Problem. */
public record ProblemView(URI type, String title, int status, String detail, String code) {
  public ProblemView {
    SourcePost.requireHttps(type);
    if (title == null || title.isBlank()) {
      throw new IllegalArgumentException("Problem title required");
    }
    if (status < 400 || status > 599) {
      throw new IllegalArgumentException("Problem status must be 4xx or 5xx");
    }
    if (detail == null || detail.isBlank()) {
      throw new IllegalArgumentException("Problem detail required");
    }
    if (code == null || code.isBlank() || !code.matches("[A-Z0-9_]{1,64}")) {
      throw new IllegalArgumentException("Problem code must match [A-Z0-9_]{1,64}");
    }
    Objects.requireNonNull(type);
  }
}
