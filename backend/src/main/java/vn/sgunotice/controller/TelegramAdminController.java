package vn.sgunotice.controller;

import java.security.Principal;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import vn.sgunotice.dto.*;
import vn.sgunotice.service.OperationException;
import vn.sgunotice.service.TelegramOutboxService;

/** Admin-only Telegram policy, outbox management, and protected test delivery routes. */
@RestController
@Profile("!foundation")
@RequestMapping(value = "/api/admin/telegram", produces = MediaType.APPLICATION_JSON_VALUE)
public class TelegramAdminController {
  public record PolicyUpdateInput(boolean enabled, String activateFrom) {}

  private final TelegramOutboxService telegram;

  public TelegramAdminController(TelegramOutboxService telegram) {
    this.telegram = telegram;
  }

  @GetMapping("/status")
  public TelegramAdminStatusView status() {
    return telegram.adminStatus();
  }

  @PutMapping(value = "/policy", consumes = MediaType.APPLICATION_JSON_VALUE)
  public TelegramPolicyView updatePolicy(@RequestBody PolicyUpdateInput input, Principal p) {
    Instant cutoff = null;
    if (input != null && input.activateFrom() != null && !input.activateFrom().isBlank()) {
      try {
        cutoff = Instant.parse(input.activateFrom().trim());
      } catch (DateTimeParseException ex) {
        throw new OperationException(400, "INVALID_ACTIVATE_FROM");
      }
    }
    return telegram.updatePolicy(input != null && input.enabled(), cutoff, p.getName());
  }

  @GetMapping("/outbox")
  public List<TelegramOutboxItemView> outbox(
      @RequestParam(name = "state", required = false) String state) {
    return telegram.listOutbox(state);
  }

  @PostMapping("/dispatch")
  public TelegramDispatchReport dispatch() {
    return telegram.dispatchBatch();
  }

  @PostMapping("/outbox/{id}/retry")
  public TelegramOutboxItemView retry(@PathVariable UUID id, Principal p) {
    return telegram.retryOutboxItem(id, p.getName());
  }

  @PostMapping("/outbox/{id}/cancel")
  public TelegramOutboxItemView cancel(@PathVariable UUID id, Principal p) {
    return telegram.cancelOutboxItem(id, p.getName());
  }

  @PostMapping("/test-message")
  public TelegramTestMessageResult testMessage(Principal p) {
    return telegram.sendTestMessage(p.getName());
  }
}
