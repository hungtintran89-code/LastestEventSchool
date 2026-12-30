package vn.sgunotice.controller;

import java.util.List;
import java.util.UUID;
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
      @RequestParam(name = "facultyId", required = false) String rawFacultyId,
      @RequestParam(name = "facultyIds", required = false) String rawFacultyIds,
      @RequestParam(name = "commonOnly", required = false) String rawCommonOnly,
      @RequestParam(name = "includeCommon", required = false) String rawIncludeCommon) {
    boolean commonOnly =
        QueryParameters.optionalBoolean(rawCommonOnly, "commonOnly", "INVALID_COMMON_ONLY");
    boolean includeCommon =
        QueryParameters.optionalBooleanDefaultTrue(
            rawIncludeCommon, "includeCommon", "INVALID_INCLUDE_COMMON");
    List<UUID> facultyIds =
        QueryParameters.resolveFacultySelection(rawFacultyId, rawFacultyIds, commonOnly);
    QueryParameters.validateIncludeCommon(includeCommon, commonOnly, facultyIds);
    return sourceStatusService.sources(facultyIds, commonOnly, includeCommon);
  }
}
