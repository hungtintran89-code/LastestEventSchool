package vn.sgunotice.controller;

import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.sgunotice.dto.SourceView;
import vn.sgunotice.service.PublicQueryService;

@RestController
@Profile("!foundation")
@RequestMapping("/api/v1/sources")
public class SourceController {
  private final PublicQueryService sourceStatusService;

  public SourceController(PublicQueryService sourceStatusService) {
    this.sourceStatusService = sourceStatusService;
  }

  @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
  public List<SourceView> listSources(
      @RequestParam(name = "facultyId", required = false) String rawFacultyId) {
    return sourceStatusService.sources(
        QueryParameters.optionalUuid(rawFacultyId, "facultyId", "INVALID_FACULTY_ID"));
  }
}
