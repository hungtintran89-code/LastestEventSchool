package vn.sgunotice.controller;

import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import vn.sgunotice.dto.FacultyView;
import vn.sgunotice.service.PublicQueryService;

@RestController
@Profile("!foundation")
@RequestMapping("/api/v1/faculties")
public class FacultyController {
  private final PublicQueryService service;

  public FacultyController(PublicQueryService service) {
    this.service = service;
  }

  @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
  public List<FacultyView> listFaculties() {
    return service.faculties();
  }
}
