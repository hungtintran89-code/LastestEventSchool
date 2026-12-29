package vn.sgunotice.crawler.spi;

import java.util.Objects;

/** Safe code only; do not embed request headers, source response bodies or tokens. */
public final class SourceAccessException extends Exception {
  public enum Code {
    AUTH_REQUIRED,
    BLOCKED,
    BUDGET_EXHAUSTED,
    RATE_LIMITED,
    TIMEOUT,
    UNAVAILABLE,
    PARSE_ERROR,
    INVALID_RESPONSE
  }

  private final Code code;

  public SourceAccessException(Code code) {
    super(Objects.requireNonNull(code).name());
    this.code = code;
  }

  public Code code() {
    return code;
  }
}
