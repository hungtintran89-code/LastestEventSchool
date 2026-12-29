package vn.sgunotice.dto;

/**
 * Admin update payloads for hot-swapping Telegram Bot, Email SMTP, and Gemini AI settings (D-30).
 * Blank secret fields retain the currently stored secret; explicit clearSecret=true clears it.
 */
public final class AdminIntegrationSettingsUpdate {
  private AdminIntegrationSettingsUpdate() {}

  public record TelegramInput(
      boolean dispatcherEnabled, String botUsername, String botToken, boolean clearBotToken) {}

  public record MailInput(
      boolean enabled,
      String host,
      int port,
      String username,
      String password,
      boolean clearPassword,
      String fromAddress,
      String fromName,
      boolean startTls,
      boolean ssl,
      String publicBaseUrl) {}

  public record AiInput(
      boolean enabled,
      String model,
      String apiKey,
      boolean clearApiKey,
      double minConfidence,
      int dailyBudget) {}
}
