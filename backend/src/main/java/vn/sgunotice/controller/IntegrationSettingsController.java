package vn.sgunotice.controller;

import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.sgunotice.dto.AdminIntegrationSettingsUpdate;
import vn.sgunotice.dto.AdminIntegrationSettingsView;
import vn.sgunotice.service.RuntimeSettingsService;

/** Authenticated & CSRF-protected admin endpoints for hot-swapping Telegram, Email & AI config. */
@RestController
@Profile("!foundation")
@RequestMapping(value = "/api/admin/settings", produces = MediaType.APPLICATION_JSON_VALUE)
public class IntegrationSettingsController {
  private final RuntimeSettingsService service;

  public IntegrationSettingsController(RuntimeSettingsService service) {
    this.service = service;
  }

  @GetMapping
  public AdminIntegrationSettingsView get() {
    return service.view();
  }

  @PutMapping(value = "/telegram", consumes = MediaType.APPLICATION_JSON_VALUE)
  public AdminIntegrationSettingsView updateTelegram(
      @RequestBody AdminIntegrationSettingsUpdate.TelegramInput input, Authentication auth) {
    return service.updateTelegram(input, auth.getName());
  }

  @PutMapping(value = "/mail", consumes = MediaType.APPLICATION_JSON_VALUE)
  public AdminIntegrationSettingsView updateMail(
      @RequestBody AdminIntegrationSettingsUpdate.MailInput input, Authentication auth) {
    return service.updateMail(input, auth.getName());
  }

  @PutMapping(value = "/ai", consumes = MediaType.APPLICATION_JSON_VALUE)
  public AdminIntegrationSettingsView updateAi(
      @RequestBody AdminIntegrationSettingsUpdate.AiInput input, Authentication auth) {
    return service.updateAi(input, auth.getName());
  }
}
