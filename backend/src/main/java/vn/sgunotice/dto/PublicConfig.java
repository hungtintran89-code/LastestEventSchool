package vn.sgunotice.dto;

import java.net.URI;

public record PublicConfig(
    String facultyKey, String facultyName, boolean telegramEnabled, URI telegramChannelUrl) {
  public PublicConfig {
    if (telegramEnabled && telegramChannelUrl == null)
      throw new IllegalArgumentException("Enabled CTA requires channel URL");
    if (!telegramEnabled && telegramChannelUrl != null)
      throw new IllegalArgumentException("Disabled CTA must not expose an unapproved URL");
  }
}
