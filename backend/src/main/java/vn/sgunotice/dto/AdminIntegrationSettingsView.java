package vn.sgunotice.dto;

/**
 * Write-only-secret admin view of live Telegram Bot, Email SMTP, and Gemini AI settings (D-30).
 * Never exposes raw bot tokens, SMTP passwords, or AI API keys.
 */
public record AdminIntegrationSettingsView(
    boolean dispatcherEnabled,
    String telegramBotUsername,
    boolean telegramBotTokenSet,
    boolean mailEnabled,
    String mailHost,
    int mailPort,
    String mailUsername,
    String mailFromAddress,
    String mailFromName,
    boolean mailStartTls,
    boolean mailSsl,
    String mailPublicBaseUrl,
    boolean mailPasswordSet,
    boolean aiEnabled,
    String aiModel,
    double aiMinConfidence,
    int aiDailyBudget,
    boolean aiApiKeySet,
    boolean persistentEncryptionKeyConfigured) {}
