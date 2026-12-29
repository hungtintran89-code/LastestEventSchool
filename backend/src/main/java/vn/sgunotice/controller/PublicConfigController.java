package vn.sgunotice.controller;

import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.sgunotice.dto.PublicConfig;
import vn.sgunotice.service.PublicConfigService;

@RestController
@Profile("!foundation")
@RequestMapping("/api/v1/public-config")
public class PublicConfigController {
  private final PublicConfigService publicConfigService;

  public PublicConfigController(PublicConfigService publicConfigService) {
    this.publicConfigService = publicConfigService;
  }

  @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
  public PublicConfig getPublicConfig() {
    return publicConfigService.getPublicConfig();
  }
}
