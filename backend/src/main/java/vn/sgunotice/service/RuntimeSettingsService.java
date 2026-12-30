package vn.sgunotice.service;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import vn.sgunotice.config.AppProperties;
import vn.sgunotice.config.DrlAiProperties;
import vn.sgunotice.config.MailProperties;
import vn.sgunotice.config.TelegramProperties;
import vn.sgunotice.dto.AdminIntegrationSettingsUpdate;
import vn.sgunotice.dto.AdminIntegrationSettingsView;
import vn.sgunotice.repository.RuntimeSettingsRepository;

/**
 * Hot-swappable runtime configuration for Telegram Bot, Email SMTP, and Gemini DRL AI (D-30).
 *
 * <p>Precedence: admin-saved DB overrides (secrets encrypted at rest via AES-256-GCM) take priority
 * over static .env properties; blank secret inputs preserve existing stored secrets.
 */
@Service
@Profile("!foundation")
public class RuntimeSettingsService {
  private static final Logger log = LoggerFactory.getLogger(RuntimeSettingsService.class);

  private static final String TG_DISPATCHER = "telegram.dispatcher_enabled";
  private static final String TG_USERNAME = "telegram.bot_username";
  private static final String TG_TOKEN = "telegram.bot_token";

  private static final String MAIL_ENABLED = "mail.enabled";
  private static final String MAIL_HOST = "mail.host";
  private static final String MAIL_PORT = "mail.port";
  private static final String MAIL_USER = "mail.username";
  private static final String MAIL_PASS = "mail.password";
  private static final String MAIL_FROM = "mail.from_address";
  private static final String MAIL_FROM_NAME = "mail.from_name";
  private static final String MAIL_STARTTLS = "mail.start_tls";
  private static final String MAIL_SSL = "mail.ssl";
  private static final String MAIL_BASE_URL = "mail.public_base_url";

  private static final String AI_ENABLED = "ai.enabled";
  private static final String AI_MODEL = "ai.model";
  private static final String AI_KEY = "ai.api_key";
  private static final String AI_MIN_CONF = "ai.min_confidence";
  private static final String AI_BUDGET = "ai.daily_budget";

  public record Snapshot(TelegramProperties telegram, MailProperties mail, DrlAiProperties ai) {}

  private final RuntimeSettingsRepository repository;
  private final TelegramProperties baseTelegram;
  private final MailProperties baseMail;
  private final DrlAiProperties baseAi;
  private final SecretBox secretBox;
  private final boolean persistentKey;
  private final Clock clock;
  private volatile Snapshot cached;

  public RuntimeSettingsService(
      RuntimeSettingsRepository repository,
      AppProperties appProperties,
      TelegramProperties baseTelegram,
      MailProperties baseMail,
      DrlAiProperties baseAi,
      Clock clock) {
    this.repository = repository;
    this.baseTelegram = baseTelegram;
    this.baseMail = baseMail;
    this.baseAi = baseAi;
    this.clock = clock;

    String master = appProperties.feed().cursorHmacSecret();
    if (master != null && !master.isBlank()) {
      this.secretBox = new SecretBox(master.getBytes(StandardCharsets.UTF_8));
      this.persistentKey = true;
    } else {
      byte[] ephemeral = new byte[32];
      new SecureRandom().nextBytes(ephemeral);
      this.secretBox = new SecretBox(ephemeral);
      this.persistentKey = false;
    }
  }

  public TelegramProperties telegram() {
    return current().telegram();
  }

  public MailProperties mail() {
    return current().mail();
  }

  public DrlAiProperties ai() {
    return current().ai();
  }

  public AdminIntegrationSettingsView view() {
    Snapshot s = current();
    return new AdminIntegrationSettingsView(
        s.telegram().dispatcherEnabled(),
        s.telegram().botUsername(),
        s.telegram().botConfigured(),
        s.mail().enabled(),
        s.mail().host(),
        s.mail().port(),
        s.mail().username(),
        s.mail().fromAddress(),
        s.mail().fromName(),
        s.mail().startTls(),
        s.mail().ssl(),
        s.mail().publicBaseUrl(),
        s.mail().password() != null,
        s.ai().enabled(),
        s.ai().model(),
        s.ai().minConfidence(),
        s.ai().dailyBudget(),
        s.ai().apiKey() != null,
        persistentKey);
  }

  public synchronized AdminIntegrationSettingsView updateTelegram(
      AdminIntegrationSettingsUpdate.TelegramInput input, String actor) {
    if (input == null) {
      throw new OperationException(400, "INVALID_SETTINGS");
    }
    String cleanUser = trimOrNull(input.botUsername());
    if (cleanUser != null) {
      cleanUser = cleanUser.replaceFirst("^@", "");
      if (!cleanUser.matches("[A-Za-z0-9_]{5,64}")) {
        throw new OperationException(400, "INVALID_TELEGRAM_BOT_USERNAME");
      }
    }
    String newToken = trimOrNull(input.botToken());
    if (newToken != null && !newToken.matches("[0-9]{5,16}:[A-Za-z0-9_-]{20,64}")) {
      throw new OperationException(400, "INVALID_TELEGRAM_BOT_TOKEN");
    }

    Map<String, RuntimeSettingsRepository.SettingEntry> patch = new LinkedHashMap<>();
    patch.put(TG_DISPATCHER, plain(Boolean.toString(input.dispatcherEnabled())));
    patch.put(TG_USERNAME, plain(cleanUser == null ? "" : cleanUser));
    if (input.clearBotToken()) {
      patch.put(TG_TOKEN, secret(""));
    } else if (newToken != null) {
      patch.put(TG_TOKEN, secret(secretBox.encrypt(newToken)));
    }
    repository.upsertAll(patch, actor, clock.instant());
    repository.recordAudit(actor, "UPDATE_TELEGRAM_SETTINGS", "SAVED");
    reload();
    return view();
  }

  public synchronized AdminIntegrationSettingsView updateMail(
      AdminIntegrationSettingsUpdate.MailInput input, String actor) {
    if (input == null) {
      throw new OperationException(400, "INVALID_SETTINGS");
    }
    String host = trimOrNull(input.host());
    if (host != null && !host.matches("[A-Za-z0-9.-]{3,128}")) {
      throw new OperationException(400, "INVALID_SMTP_HOST");
    }
    int port = input.port() == 0 ? 587 : input.port();
    if (port < 1 || port > 65535) {
      throw new OperationException(400, "INVALID_SMTP_PORT");
    }
    String username = trimOrNull(input.username());
    String from = trimOrNull(input.fromAddress());
    if (from != null && !from.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]{2,}$")) {
      throw new OperationException(400, "INVALID_EMAIL");
    }
    String fromName = trimOrNull(input.fromName());
    if (fromName != null && (fromName.length() > 100 || hasCrLf(fromName))) {
      throw new OperationException(400, "INVALID_FROM_NAME");
    }
    String baseUrl = trimOrNull(input.publicBaseUrl());
    if (baseUrl != null
        && (!baseUrl.matches("^https?://[A-Za-z0-9._:-]+(?:/[^\\s]*)?$") || hasCrLf(baseUrl))) {
      throw new OperationException(400, "INVALID_PUBLIC_BASE_URL");
    }
    String newPass = trimOrNull(input.password());
    if (newPass != null && (hasCrLf(newPass) || newPass.length() > 256)) {
      throw new OperationException(400, "INVALID_SMTP_PASSWORD");
    }
    if (input.enabled() && (host == null || from == null)) {
      throw new OperationException(400, "MAIL_HOST_AND_FROM_REQUIRED");
    }

    Map<String, RuntimeSettingsRepository.SettingEntry> patch = new LinkedHashMap<>();
    patch.put(MAIL_ENABLED, plain(Boolean.toString(input.enabled())));
    patch.put(MAIL_HOST, plain(host == null ? "" : host));
    patch.put(MAIL_PORT, plain(Integer.toString(port)));
    patch.put(MAIL_USER, plain(username == null ? "" : username));
    patch.put(MAIL_FROM, plain(from == null ? "" : from));
    patch.put(MAIL_FROM_NAME, plain(fromName == null ? "Bảng tin sự kiện" : fromName));
    patch.put(MAIL_STARTTLS, plain(Boolean.toString(input.startTls())));
    patch.put(MAIL_SSL, plain(Boolean.toString(input.ssl())));
    patch.put(
        MAIL_BASE_URL,
        plain(baseUrl == null ? "http://127.0.0.1:5173" : baseUrl.replaceAll("/+$", "")));
    if (input.clearPassword()) {
      patch.put(MAIL_PASS, secret(""));
    } else if (newPass != null) {
      patch.put(MAIL_PASS, secret(secretBox.encrypt(newPass)));
    }
    repository.upsertAll(patch, actor, clock.instant());
    repository.recordAudit(actor, "UPDATE_MAIL_SETTINGS", "SAVED");
    reload();
    return view();
  }

  public synchronized AdminIntegrationSettingsView updateAi(
      AdminIntegrationSettingsUpdate.AiInput input, String actor) {
    if (input == null) {
      throw new OperationException(400, "INVALID_SETTINGS");
    }
    String model = trimOrNull(input.model());
    if (model == null) {
      model = "gemini-2.5-flash-lite";
    }
    if (!model.matches("[A-Za-z0-9._-]{3,64}")) {
      throw new OperationException(400, "INVALID_AI_MODEL");
    }
    double minConf = input.minConfidence() == 0.0 ? 0.75 : input.minConfidence();
    if (Double.isNaN(minConf) || minConf < 0.5 || minConf > 0.99) {
      throw new OperationException(400, "INVALID_AI_CONFIDENCE");
    }
    int budget = input.dailyBudget() == 0 ? 30 : input.dailyBudget();
    if (budget < 1 || budget > 500) {
      throw new OperationException(400, "INVALID_AI_BUDGET");
    }
    String newKey = trimOrNull(input.apiKey());
    if (newKey != null
        && (newKey.length() < 16
            || newKey.length() > 256
            || hasCrLf(newKey)
            || newKey.contains(" "))) {
      throw new OperationException(400, "INVALID_AI_API_KEY");
    }

    Map<String, RuntimeSettingsRepository.SettingEntry> patch = new LinkedHashMap<>();
    patch.put(AI_ENABLED, plain(Boolean.toString(input.enabled())));
    patch.put(AI_MODEL, plain(model));
    patch.put(AI_MIN_CONF, plain(Double.toString(minConf)));
    patch.put(AI_BUDGET, plain(Integer.toString(budget)));
    if (input.clearApiKey()) {
      patch.put(AI_KEY, secret(""));
    } else if (newKey != null) {
      patch.put(AI_KEY, secret(secretBox.encrypt(newKey)));
    }
    repository.upsertAll(patch, actor, clock.instant());
    repository.recordAudit(actor, "UPDATE_AI_SETTINGS", "SAVED");
    reload();
    return view();
  }

  public synchronized void invalidateCache() {
    this.cached = null;
  }

  private Snapshot current() {
    Snapshot local = this.cached;
    if (local != null) {
      return local;
    }
    synchronized (this) {
      if (this.cached == null) {
        reload();
      }
      return this.cached;
    }
  }

  private void reload() {
    Map<String, RuntimeSettingsRepository.SettingEntry> rows;
    try {
      rows = repository.loadAll();
    } catch (RuntimeException ex) {
      log.warn("Could not read runtime_integration_settings; using static env defaults");
      this.cached = new Snapshot(baseTelegram, baseMail, baseAi);
      return;
    }

    TelegramProperties tg =
        new TelegramProperties(
            boolSetting(rows, TG_DISPATCHER, baseTelegram.dispatcherEnabled()),
            baseTelegram.targetKey(),
            secretSetting(rows, TG_TOKEN, baseTelegram.botToken()),
            baseTelegram.chatId(),
            baseTelegram.apiBaseUrl(),
            baseTelegram.allowLocalTestEndpoint(),
            baseTelegram.batchSize(),
            baseTelegram.maxAttempts(),
            baseTelegram.leaseDuration(),
            baseTelegram.connectTimeout(),
            baseTelegram.requestTimeout(),
            stringSetting(rows, TG_USERNAME, baseTelegram.botUsername()));

    MailProperties mail =
        new MailProperties(
            boolSetting(rows, MAIL_ENABLED, baseMail.enabled()),
            stringSetting(rows, MAIL_HOST, baseMail.host()),
            intSetting(rows, MAIL_PORT, baseMail.port()),
            stringSetting(rows, MAIL_USER, baseMail.username()),
            secretSetting(rows, MAIL_PASS, baseMail.password()),
            stringSetting(rows, MAIL_FROM, baseMail.fromAddress()),
            stringSetting(rows, MAIL_FROM_NAME, baseMail.fromName()),
            boolSetting(rows, MAIL_STARTTLS, baseMail.startTls()),
            boolSetting(rows, MAIL_SSL, baseMail.ssl()),
            stringSetting(rows, MAIL_BASE_URL, baseMail.publicBaseUrl()),
            baseMail.connectTimeout(),
            baseMail.socketTimeout());

    DrlAiProperties ai =
        new DrlAiProperties(
            boolSetting(rows, AI_ENABLED, baseAi.enabled()),
            secretSetting(rows, AI_KEY, baseAi.apiKey()),
            stringSetting(rows, AI_MODEL, baseAi.model()),
            baseAi.apiBaseUrl(),
            baseAi.allowLocalTestEndpoint(),
            doubleSetting(rows, AI_MIN_CONF, baseAi.minConfidence()),
            intSetting(rows, AI_BUDGET, baseAi.dailyBudget()),
            baseAi.connectTimeout(),
            baseAi.requestTimeout());

    this.cached = new Snapshot(tg, mail, ai);
  }

  private String secretSetting(
      Map<String, RuntimeSettingsRepository.SettingEntry> rows, String key, String fallback) {
    RuntimeSettingsRepository.SettingEntry entry = rows.get(key);
    if (entry == null) {
      return fallback;
    }
    if (entry.valueText() == null || entry.valueText().isBlank()) {
      return null;
    }
    String decrypted = secretBox.decrypt(entry.valueText());
    return decrypted != null ? decrypted : fallback;
  }

  private static String stringSetting(
      Map<String, RuntimeSettingsRepository.SettingEntry> rows, String key, String fallback) {
    RuntimeSettingsRepository.SettingEntry entry = rows.get(key);
    if (entry == null) {
      return fallback;
    }
    return (entry.valueText() == null || entry.valueText().isBlank()) ? null : entry.valueText();
  }

  private static boolean boolSetting(
      Map<String, RuntimeSettingsRepository.SettingEntry> rows, String key, boolean fallback) {
    RuntimeSettingsRepository.SettingEntry entry = rows.get(key);
    if (entry == null || entry.valueText() == null) {
      return fallback;
    }
    return Boolean.parseBoolean(entry.valueText());
  }

  private static int intSetting(
      Map<String, RuntimeSettingsRepository.SettingEntry> rows, String key, int fallback) {
    RuntimeSettingsRepository.SettingEntry entry = rows.get(key);
    if (entry == null || entry.valueText() == null) {
      return fallback;
    }
    try {
      return Integer.parseInt(entry.valueText());
    } catch (NumberFormatException ex) {
      return fallback;
    }
  }

  private static double doubleSetting(
      Map<String, RuntimeSettingsRepository.SettingEntry> rows, String key, double fallback) {
    RuntimeSettingsRepository.SettingEntry entry = rows.get(key);
    if (entry == null || entry.valueText() == null) {
      return fallback;
    }
    try {
      return Double.parseDouble(entry.valueText());
    } catch (NumberFormatException ex) {
      return fallback;
    }
  }

  private static RuntimeSettingsRepository.SettingEntry plain(String value) {
    return new RuntimeSettingsRepository.SettingEntry(value, false);
  }

  private static RuntimeSettingsRepository.SettingEntry secret(String ciphertext) {
    return new RuntimeSettingsRepository.SettingEntry(ciphertext, true);
  }

  private static String trimOrNull(String value) {
    if (value == null) return null;
    String trimmed = value.trim();
    return trimmed.isEmpty() ? null : trimmed;
  }

  private static boolean hasCrLf(String value) {
    return value.indexOf('\r') >= 0 || value.indexOf('\n') >= 0;
  }
}
