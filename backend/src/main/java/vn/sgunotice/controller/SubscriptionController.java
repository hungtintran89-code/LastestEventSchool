package vn.sgunotice.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.sgunotice.dto.SubscriptionConfigView;
import vn.sgunotice.dto.SubscriptionReceiptView;
import vn.sgunotice.dto.SubscriptionRequestInput;
import vn.sgunotice.dto.SubscriptionUnsubscribeInput;
import vn.sgunotice.dto.SubscriptionVerifyInput;
import vn.sgunotice.service.SubscriptionNotificationService;

/** Public opt-in notification subscription endpoints (Telegram Chat ID & Email, D-28). */
@RestController
@Profile("!foundation")
@RequestMapping("/api/v1/subscriptions")
public class SubscriptionController {
  private final SubscriptionNotificationService service;

  public SubscriptionController(SubscriptionNotificationService service) {
    this.service = service;
  }

  @GetMapping(value = "/config", produces = MediaType.APPLICATION_JSON_VALUE)
  public SubscriptionConfigView config() {
    return service.publicConfig();
  }

  @PostMapping(
      value = "/request",
      consumes = MediaType.APPLICATION_JSON_VALUE,
      produces = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<SubscriptionReceiptView> request(
      @RequestBody SubscriptionRequestInput input, HttpServletRequest request) {
    SubscriptionReceiptView receipt = service.requestSubscription(input, request.getRemoteAddr());
    return ResponseEntity.status(HttpStatus.ACCEPTED).body(receipt);
  }

  @PostMapping(
      value = "/verify",
      consumes = MediaType.APPLICATION_JSON_VALUE,
      produces = MediaType.APPLICATION_JSON_VALUE)
  public SubscriptionReceiptView verify(@RequestBody SubscriptionVerifyInput input) {
    return service.verify(input);
  }

  @PostMapping(
      value = "/unsubscribe-request",
      consumes = MediaType.APPLICATION_JSON_VALUE,
      produces = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<SubscriptionReceiptView> requestUnsubscribe(
      @RequestBody SubscriptionRequestInput input, HttpServletRequest request) {
    SubscriptionReceiptView receipt = service.requestUnsubscribe(input, request.getRemoteAddr());
    return ResponseEntity.status(HttpStatus.ACCEPTED).body(receipt);
  }

  @PostMapping(
      value = "/unsubscribe-verify",
      consumes = MediaType.APPLICATION_JSON_VALUE,
      produces = MediaType.APPLICATION_JSON_VALUE)
  public SubscriptionReceiptView verifyUnsubscribe(@RequestBody SubscriptionVerifyInput input) {
    return service.verifyUnsubscribe(input);
  }

  @PostMapping(
      value = "/unsubscribe",
      consumes = MediaType.APPLICATION_JSON_VALUE,
      produces = MediaType.APPLICATION_JSON_VALUE)
  public SubscriptionReceiptView unsubscribe(@RequestBody SubscriptionUnsubscribeInput input) {
    return service.unsubscribe(input == null ? null : input.token());
  }
}
