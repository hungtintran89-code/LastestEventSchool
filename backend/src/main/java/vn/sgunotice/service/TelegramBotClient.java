package vn.sgunotice.service;

import java.io.IOException;
import java.net.ConnectException;
import java.net.ProxySelector;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.sgunotice.config.TelegramProperties;

/**
 * Credential-safe Telegram Bot API client using pure java.net.http.HttpClient.
 *
 * <p>Never logs, stores, or returns the bot token in any exception or result.
 */
@Component
@Profile("!foundation")
public class TelegramBotClient {
  public enum Outcome {
    SENT,
    RATE_LIMITED,
    RETRYABLE,
    UNCERTAIN,
    PERMANENT
  }

  public record SendResult(
      Outcome outcome, String messageId, int retryAfterSeconds, String errorCode) {
    public static SendResult sent(String messageId) {
      return new SendResult(Outcome.SENT, messageId, 0, null);
    }

    public static SendResult rateLimited(int retryAfterSeconds) {
      return new SendResult(
          Outcome.RATE_LIMITED,
          null,
          Math.clamp(retryAfterSeconds, 5, 3600),
          "TELEGRAM_RATE_LIMITED");
    }

    public static SendResult retryable(String errorCode) {
      return new SendResult(Outcome.RETRYABLE, null, 0, errorCode);
    }

    public static SendResult uncertain(String errorCode) {
      return new SendResult(Outcome.UNCERTAIN, null, 0, errorCode);
    }

    public static SendResult permanent(String errorCode) {
      return new SendResult(Outcome.PERMANENT, null, 0, errorCode);
    }
  }

  private final TelegramProperties fallbackProps;
  private final RuntimeSettingsService settings;
  private final JsonMapper json;
  private final HttpClient http;

  public TelegramBotClient(TelegramProperties props, JsonMapper json) {
    this(props, null, json);
  }

  @org.springframework.beans.factory.annotation.Autowired
  public TelegramBotClient(
      TelegramProperties props, RuntimeSettingsService settings, JsonMapper json) {
    this.fallbackProps = props;
    this.settings = settings;
    this.json = json;
    this.http =
        HttpClient.newBuilder()
            .connectTimeout(props.connectTimeout())
            .followRedirects(HttpClient.Redirect.NEVER)
            .proxy(ProxySelector.of(null))
            .build();
  }

  private TelegramProperties activeProps() {
    return settings != null ? settings.telegram() : fallbackProps;
  }

  public SendResult sendMessage(String text) {
    TelegramProperties props = activeProps();
    if (!props.credentialsConfigured()) {
      return SendResult.permanent("TELEGRAM_NOT_CONFIGURED");
    }
    return sendMessageTo(props.chatId(), text);
  }

  public SendResult sendMessageTo(String targetChatId, String text) {
    TelegramProperties props = activeProps();
    if (!props.botConfigured() || targetChatId == null || targetChatId.isBlank()) {
      return SendResult.permanent("TELEGRAM_NOT_CONFIGURED");
    }
    URI endpoint = buildEndpoint(props);
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("chat_id", targetChatId.trim());
    body.put("text", text);
    body.put("disable_web_page_preview", false);
    byte[] payload = json.writeValueAsBytes(body);

    HttpRequest request =
        HttpRequest.newBuilder(endpoint)
            .timeout(props.requestTimeout())
            .header("Content-Type", "application/json; charset=UTF-8")
            .header("Accept", "application/json")
            .header("User-Agent", "LatestEventSchool/0.1 telegram-outbox")
            .POST(HttpRequest.BodyPublishers.ofByteArray(payload))
            .build();

    try {
      HttpResponse<String> response =
          http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
      return interpretResponse(response.statusCode(), response.body());
    } catch (HttpTimeoutException ex) {
      // Request may already have reached Telegram; never blindly duplicate-send.
      return SendResult.uncertain("TELEGRAM_TIMEOUT_UNCERTAIN");
    } catch (ConnectException | UnknownHostException ex) {
      return SendResult.retryable("TELEGRAM_CONNECT_FAILED");
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
      return SendResult.uncertain("TELEGRAM_INTERRUPTED_UNCERTAIN");
    } catch (IOException ex) {
      return SendResult.uncertain("TELEGRAM_IO_UNCERTAIN");
    }
  }

  public static String redactToken(String text, String token) {
    if (text == null) {
      return "";
    }
    String result = text;
    if (token != null && !token.isBlank()) {
      result = result.replace(token, "[REDACTED]");
    }
    return result.replaceAll("bot[0-9]{5,16}:[A-Za-z0-9_-]{20,}", "bot[REDACTED]");
  }

  private static URI buildEndpoint(TelegramProperties props) {
    URI base = URI.create(props.apiBaseUrl());
    validateBaseUri(base, props.allowLocalTestEndpoint());
    return URI.create(base.toString() + "/bot" + props.botToken() + "/sendMessage");
  }

  static void validateBaseUri(URI base, boolean allowLocalTestEndpoint) {
    String scheme = base.getScheme() == null ? "" : base.getScheme().toLowerCase(Locale.ROOT);
    String host = base.getHost() == null ? "" : base.getHost().toLowerCase(Locale.ROOT);
    if (base.getRawUserInfo() != null
        || base.getRawQuery() != null
        || base.getRawFragment() != null
        || (base.getRawPath() != null && !base.getRawPath().isEmpty())) {
      throw new IllegalStateException("Telegram API base URL must be a clean origin");
    }
    if ("https".equals(scheme) && "api.telegram.org".equals(host) && base.getPort() == -1) {
      return;
    }
    if (allowLocalTestEndpoint
        && "http".equals(scheme)
        && ("127.0.0.1".equals(host) || "localhost".equals(host))
        && base.getPort() > 0) {
      return;
    }
    throw new IllegalStateException("Disallowed Telegram API endpoint host");
  }

  private SendResult interpretResponse(int status, String body) {
    JsonNode parsed = null;
    if (body != null && !body.isBlank() && body.length() <= 1_048_576) {
      try {
        parsed = json.readTree(body);
      } catch (Exception ignored) {
      }
    }
    if (status == 200) {
      if (parsed != null
          && parsed.path("ok").asBoolean(false)
          && !parsed.path("result").path("message_id").isMissingNode()) {
        String messageId = parsed.path("result").path("message_id").asString();
        if (messageId != null && !messageId.isBlank() && messageId.length() <= 64) {
          return SendResult.sent(messageId);
        }
      }
      return SendResult.uncertain("TELEGRAM_INVALID_OK_RESPONSE");
    }
    if (status == 429) {
      int retryAfter =
          parsed != null ? parsed.path("parameters").path("retry_after").asInt(60) : 60;
      return SendResult.rateLimited(retryAfter);
    }
    if (status >= 500) {
      return SendResult.retryable("TELEGRAM_SERVER_ERROR");
    }
    if (status == 401) {
      return SendResult.permanent("TELEGRAM_UNAUTHORIZED");
    }
    if (status == 403) {
      return SendResult.permanent("TELEGRAM_FORBIDDEN");
    }
    return SendResult.permanent("TELEGRAM_BAD_REQUEST");
  }
}
