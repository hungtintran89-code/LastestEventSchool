package vn.sgunotice.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Optional free-tier AI classifier settings for gray-zone DRL announcements (D-29). API key is
 * never logged or serialized.
 */
@ConfigurationProperties(prefix = "app.drl-ai")
public record DrlAiProperties(
    boolean enabled,
    String apiKey,
    String model,
    String apiBaseUrl,
    boolean allowLocalTestEndpoint,
    double minConfidence,
    int dailyBudget,
    Duration connectTimeout,
    Duration requestTimeout) {
  public DrlAiProperties {
    apiKey = (apiKey == null || apiKey.isBlank()) ? null : apiKey.trim();
    model = (model == null || model.isBlank()) ? "gemini-2.5-flash-lite" : model.trim();
    if (!model.matches("[A-Za-z0-9._-]{3,64}")) {
      throw new IllegalArgumentException("Invalid DRL AI model name");
    }
    apiBaseUrl =
        (apiBaseUrl == null || apiBaseUrl.isBlank())
            ? "https://generativelanguage.googleapis.com"
            : apiBaseUrl.trim().replaceAll("/+$", "");
    minConfidence = minConfidence == 0.0 ? 0.75 : minConfidence;
    dailyBudget = dailyBudget == 0 ? 30 : dailyBudget;
    connectTimeout = connectTimeout == null ? Duration.ofSeconds(5) : connectTimeout;
    requestTimeout = requestTimeout == null ? Duration.ofSeconds(12) : requestTimeout;
    if (minConfidence < 0.5 || minConfidence > 0.99) {
      throw new IllegalArgumentException("DRL AI minConfidence must be between 0.5 and 0.99");
    }
    if (dailyBudget < 1 || dailyBudget > 500) {
      throw new IllegalArgumentException("DRL AI dailyBudget must be between 1 and 500");
    }
  }

  public boolean isConfigured() {
    return enabled && apiKey != null;
  }

  @Override
  public String toString() {
    return "DrlAiProperties[enabled="
        + enabled
        + ", model="
        + model
        + ", configured="
        + isConfigured()
        + ", dailyBudget="
        + dailyBudget
        + "]";
  }
}
