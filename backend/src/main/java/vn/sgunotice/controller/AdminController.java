package vn.sgunotice.controller;

import java.security.Principal;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import vn.sgunotice.dto.*;
import vn.sgunotice.service.*;

/** Every route is protected by the dedicated admin SecurityFilterChain and CSRF for writes. */
@RestController
@Profile("!foundation")
@RequestMapping(value = "/api/admin", produces = MediaType.APPLICATION_JSON_VALUE)
public class AdminController {
  public record FacultyInput(String key, String name) {}

  public record SourceUpdate(AdminSourceInput source, long version) {}

  public record EnabledInput(boolean enabled, long version) {}

  public record FeedbackStatusInput(String status) {}

  private final SourceAdminService admin;
  private final SyncService sync;
  private final FeedbackService feedback;

  public AdminController(SourceAdminService admin, SyncService sync, FeedbackService feedback) {
    this.admin = admin;
    this.sync = sync;
    this.feedback = feedback;
  }

  @GetMapping("/faculties")
  public List<FacultyView> faculties() {
    return admin.faculties();
  }

  @PostMapping(value = "/faculties", consumes = MediaType.APPLICATION_JSON_VALUE)
  public FacultyView createFaculty(@RequestBody FacultyInput i, Principal p) {
    return admin.faculty(null, i.key(), i.name(), p.getName());
  }

  @PutMapping(value = "/faculties/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
  public FacultyView updateFaculty(
      @PathVariable UUID id, @RequestBody FacultyInput i, Principal p) {
    return admin.faculty(id, i.key(), i.name(), p.getName());
  }

  @DeleteMapping("/faculties/{id}")
  public ResponseEntity<Void> deleteFaculty(@PathVariable UUID id, Principal p) {
    admin.deleteFaculty(id, p.getName());
    return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
  }

  @GetMapping("/sources")
  public List<SourceConfiguration> sources() {
    return admin.list();
  }

  @PostMapping(value = "/sources/preview", consumes = MediaType.APPLICATION_JSON_VALUE)
  public SourceGateway.Inspection preview(@RequestBody AdminSourceInput i) {
    return admin.preview(i);
  }

  @PostMapping(value = "/sources", consumes = MediaType.APPLICATION_JSON_VALUE)
  public SourceConfiguration create(@RequestBody AdminSourceInput i, Principal p) {
    return admin.create(i, p.getName());
  }

  @PutMapping(value = "/sources/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
  public SourceConfiguration update(
      @PathVariable UUID id, @RequestBody SourceUpdate i, Principal p) {
    return admin.update(id, i.source(), i.version(), p.getName());
  }

  @PostMapping("/sources/{id}/validate")
  public SourceConfiguration validate(@PathVariable UUID id, Principal p) {
    return admin.validateExisting(id, p.getName());
  }

  @PutMapping(value = "/sources/{id}/enabled", consumes = MediaType.APPLICATION_JSON_VALUE)
  public SourceConfiguration enabled(
      @PathVariable UUID id, @RequestBody EnabledInput i, Principal p) {
    return admin.enabled(id, i.enabled(), i.version(), p.getName());
  }

  @DeleteMapping("/sources/{id}")
  public ResponseEntity<Void> deleteSource(
      @PathVariable UUID id, @RequestParam("version") long version, Principal p) {
    admin.deleteSource(id, version, p.getName());
    return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
  }

  @PostMapping("/sources/{id}/sync")
  public SyncReport sync(@PathVariable UUID id) {
    return sync.run(id, false);
  }

  @GetMapping("/sources/{id}/runs")
  public List<AdminRunView> runs(@PathVariable UUID id) {
    return admin.runs(id);
  }

  @GetMapping("/sources/{id}/checkpoint")
  public Map<String, Object> checkpoint(@PathVariable UUID id) {
    return admin.checkpoint(id);
  }

  @GetMapping("/feedback")
  public List<AdminFeedbackView> feedbackList(
      @RequestParam(name = "status", required = false) String status) {
    return feedback.listForAdmin(status);
  }

  @PutMapping(value = "/feedback/{id}/status", consumes = MediaType.APPLICATION_JSON_VALUE)
  public AdminFeedbackView updateFeedbackStatus(
      @PathVariable UUID id, @RequestBody FeedbackStatusInput input, Principal p) {
    return feedback.updateStatus(id, input == null ? null : input.status(), p.getName());
  }

  @DeleteMapping("/feedback/{id}")
  public ResponseEntity<Void> deleteFeedback(@PathVariable UUID id, Principal p) {
    feedback.delete(id, p.getName());
    return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
  }
}
