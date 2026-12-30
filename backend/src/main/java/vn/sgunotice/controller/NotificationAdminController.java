package vn.sgunotice.controller;

import java.util.Map;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.sgunotice.dto.AdminNotificationSummaryView;
import vn.sgunotice.dto.TelegramDispatchReport;
import vn.sgunotice.dto.TelegramTestMessageResult;
import vn.sgunotice.service.SubscriptionNotificationService;
import vn.sgunotice.service.TelegramOutboxService;

/** Authenticated & CSRF-protected admin endpoints for personal Telegram/Email notifications. */
@RestController
@Profile("!foundation")
@RequestMapping("/api/admin/notifications")
public class NotificationAdminController {
  public record TestEmailInput(String email) {}

  public record TestTelegramInput(String chatId) {}

  private final SubscriptionNotificationService subscriptionService;
  private final TelegramOutboxService channelOutboxService;

  public NotificationAdminController(
      SubscriptionNotificationService subscriptionService,
      TelegramOutboxService channelOutboxService) {
    this.subscriptionService = subscriptionService;
    this.channelOutboxService = channelOutboxService;
  }

  @GetMapping(value = "/summary", produces = MediaType.APPLICATION_JSON_VALUE)
  public AdminNotificationSummaryView summary(
      @RequestParam(name = "state", required = false) String state) {
    return subscriptionService.adminSummary(state);
  }

  @PostMapping(value = "/dispatch", produces = MediaType.APPLICATION_JSON_VALUE)
  public Map<String, TelegramDispatchReport> dispatch() {
    TelegramDispatchReport personal = subscriptionService.dispatchBatch();
    TelegramDispatchReport channel = channelOutboxService.dispatchBatch();
    return Map.of("personal", personal, "channel", channel);
  }

  @PostMapping(value = "/deliveries/{id}/retry", produces = MediaType.APPLICATION_JSON_VALUE)
  public Map<String, String> retry(@PathVariable("id") UUID id, Authentication auth) {
    subscriptionService.adminRetryDelivery(id, auth.getName());
    return Map.of("id", id.toString(), "state", "PENDING");
  }

  @PostMapping(value = "/deliveries/{id}/cancel", produces = MediaType.APPLICATION_JSON_VALUE)
  public Map<String, String> cancel(@PathVariable("id") UUID id, Authentication auth) {
    subscriptionService.adminCancelDelivery(id, auth.getName());
    return Map.of("id", id.toString(), "state", "CANCELLED");
  }

  @PostMapping(
      value = "/test-email",
      consumes = MediaType.APPLICATION_JSON_VALUE,
      produces = MediaType.APPLICATION_JSON_VALUE)
  public TelegramTestMessageResult testEmail(
      @RequestBody TestEmailInput input, Authentication auth) {
    return subscriptionService.sendAdminTestEmail(
        input == null ? null : input.email(), auth.getName());
  }

  @PostMapping(
      value = "/test-telegram",
      consumes = MediaType.APPLICATION_JSON_VALUE,
      produces = MediaType.APPLICATION_JSON_VALUE)
  public TelegramTestMessageResult testTelegram(
      @RequestBody TestTelegramInput input, Authentication auth) {
    return subscriptionService.sendAdminTestTelegram(
        input == null ? null : input.chatId(), auth.getName());
  }
}
