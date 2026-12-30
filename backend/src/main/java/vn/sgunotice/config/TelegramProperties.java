package vn.sgunotice.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Telegram notification dispatcher settings. Bot token is never logged or serialized. */
@ConfigurationProperties(prefix = "app.telegram")
public record TelegramProperties(
    boolean dispatcherEnabled,
    String targetKey,
    String botToken,
    String chatId,
    String apiBaseUrl,
    boolean allowLocalTestEndpoint,
    int batchSize,
    int maxAttempts,
    Duration leaseDuration,
    Duration connectTimeout,
    Duration requestTimeout,
    String botUsername) {
  public TelegramProperties {
    targetKey =
        (targetKey == null || targetKey.isBlank()) ? "sgu-public-channel" : targetKey.trim();
    if (!targetKey.matches("[a-z0-9][a-z0-9._-]{0,63}")) {
      throw new IllegalArgumentException("Invalid Telegram target key");
    }
    botToken = (botToken == null || botToken.isBlank()) ? null : botToken.trim();
    chatId = (chatId == null || chatId.isBlank()) ? null : chatId.trim();
    apiBaseUrl =
        (apiBaseUrl == null || apiBaseUrl.isBlank())
            ? "https://api.telegram.org"
            : apiBaseUrl.trim().replaceAll("/+$", "");
    batchSize = batchSize == 0 ? 10 : batchSize;
    maxAttempts = maxAttempts == 0 ? 5 : maxAttempts;
    leaseDuration = leaseDuration == null ? Duration.ofMinutes(2) : leaseDuration;
    connectTimeout = connectTimeout == null ? Duration.ofSeconds(5) : connectTimeout;
    requestTimeout = requestTimeout == null ? Duration.ofSeconds(15) : requestTimeout;
    if (botUsername == null || botUsername.isBlank()) {
      botUsername = null;
    } else {
      String cleaned = botUsername.trim().replaceFirst("^@", "");
      if (!cleaned.matches("[A-Za-z0-9_]{5,64}")) {
        throw new IllegalArgumentException("Invalid Telegram bot username");
      }
      botUsername = cleaned;
    }
    if (batchSize < 1 || batchSize > 50) {
      throw new IllegalArgumentException("Telegram batch size must be 1..50");
    }
    if (maxAttempts < 1 || maxAttempts > 10) {
      throw new IllegalArgumentException("Telegram max attempts must be 1..10");
    }
    if (leaseDuration.toSeconds() < 10 || leaseDuration.toMinutes() > 30) {
      throw new IllegalArgumentException("Telegram lease duration outside safe bounds");
    }
  }

  /** True when Bot Token is set (enough to message verified individual subscriber chat IDs). */
  public boolean botConfigured() {
    return botToken != null;
  }

  /** True when both Bot Token and shared channel chatId are configured. */
  public boolean credentialsConfigured() {
    return botToken != null && chatId != null;
  }

  @Override
  public String toString() {
    return "TelegramProperties[dispatcherEnabled="
        + dispatcherEnabled
        + ", targetKey="
        + targetKey
        + ", botConfigured="
        + botConfigured()
        + ", channelConfigured="
        + credentialsConfigured()
        + "]";
  }
}
