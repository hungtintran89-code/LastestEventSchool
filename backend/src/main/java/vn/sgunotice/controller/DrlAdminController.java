package vn.sgunotice.controller;

import java.security.Principal;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import vn.sgunotice.service.DrlService;

@RestController
@Profile("!foundation")
@RequestMapping(value = "/api/admin/drl", produces = MediaType.APPLICATION_JSON_VALUE)
public class DrlAdminController {
  private final DrlService service;

  public DrlAdminController(DrlService service) {
    this.service = service;
  }

  @GetMapping
  public DrlService.ReviewPage list(
      @RequestParam(defaultValue = "REVIEW") String status,
      @RequestParam(defaultValue = "0") int offset) {
    return service.list(status, offset);
  }

  @PostMapping("/process")
  public java.util.Map<String, Integer> process() {
    return java.util.Map.of("processed", service.processBatch());
  }

  @PutMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
  public java.util.Map<String, Boolean> review(
      @PathVariable UUID id, @RequestBody DrlService.ReviewInput input, Principal principal) {
    service.review(id, input, principal.getName());
    return java.util.Map.of("saved", true);
  }
}
