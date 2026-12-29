package vn.sgunotice.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.sgunotice.dto.FeedbackReceipt;
import vn.sgunotice.dto.FeedbackSubmission;
import vn.sgunotice.service.FeedbackService;

/**
 * Dedicated public feedback submission endpoint (D-25). All other /api/v1 routes stay read-only.
 */
@RestController
@Profile("!foundation")
@RequestMapping("/api/v1/feedback")
public class FeedbackController {
  private final FeedbackService feedbackService;

  public FeedbackController(FeedbackService feedbackService) {
    this.feedbackService = feedbackService;
  }

  @PostMapping(
      consumes = MediaType.APPLICATION_JSON_VALUE,
      produces = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<FeedbackReceipt> submit(
      @RequestBody FeedbackSubmission input, HttpServletRequest request) {
    FeedbackReceipt receipt = feedbackService.submit(input, request.getRemoteAddr());
    return ResponseEntity.status(HttpStatus.CREATED).body(receipt);
  }
}
