package vn.sgunotice.controller;

import java.net.URI;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.sgunotice.dto.FeedPage;
import vn.sgunotice.service.FeedReadService;
import vn.sgunotice.service.InvalidRequestException;
import vn.sgunotice.service.PublicQueryService;

@RestController
@Profile("!foundation")
@RequestMapping("/api/v1/announcements")
public class AnnouncementController {
  private static final Pattern STRICT_LIMIT = Pattern.compile("^[1-9][0-9]{0,2}$");
  private static final URI INVALID_REQUEST_TYPE =
      URI.create("https://sgunotice.invalid/problems/invalid-request");

  private final PublicQueryService feedReadService;

  public AnnouncementController(PublicQueryService feedReadService) {
    this.feedReadService = feedReadService;
  }

  @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
  public FeedPage listAnnouncements(
      @RequestParam(name = "limit", required = false) String rawLimit,
      @RequestParam(name = "sourceId", required = false) String rawSourceId,
      @RequestParam(name = "facultyId", required = false) String rawFacultyId,
      @RequestParam(name = "facultyIds", required = false) String rawFacultyIds,
      @RequestParam(name = "commonOnly", required = false) String rawCommonOnly,
      @RequestParam(name = "includeCommon", required = false) String rawIncludeCommon,
      @RequestParam(name = "drlOnly", required = false) String rawDrlOnly,
      @RequestParam(name = "cursor", required = false) String rawCursor) {
    Integer limit = parseStrictLimit(rawLimit);
    UUID sourceId = QueryParameters.optionalUuid(rawSourceId, "sourceId", "INVALID_SOURCE_ID");
    boolean commonOnly =
        QueryParameters.optionalBoolean(rawCommonOnly, "commonOnly", "INVALID_COMMON_ONLY");
    boolean includeCommon =
        QueryParameters.optionalBooleanDefaultTrue(
            rawIncludeCommon, "includeCommon", "INVALID_INCLUDE_COMMON");
    List<UUID> facultyIds =
        QueryParameters.resolveFacultySelection(rawFacultyId, rawFacultyIds, commonOnly);
    QueryParameters.validateIncludeCommon(includeCommon, commonOnly, facultyIds);
    boolean drlOnly = QueryParameters.optionalBoolean(rawDrlOnly, "drlOnly", "INVALID_DRL_ONLY");
    return feedReadService.feed(
        limit, sourceId, facultyIds, commonOnly, includeCommon, drlOnly, rawCursor);
  }

  private static Integer parseStrictLimit(String rawLimit) {
    if (rawLimit == null) {
      return null;
    }
    if (!STRICT_LIMIT.matcher(rawLimit).matches()) {
      throw new InvalidRequestException(
          "INVALID_LIMIT",
          INVALID_REQUEST_TYPE,
          "Invalid limit",
          "Parameter 'limit' must be an integer between 1 and 100.");
    }
    int parsed = Integer.parseInt(rawLimit);
    if (parsed < FeedReadService.MIN_LIMIT || parsed > FeedReadService.MAX_LIMIT) {
      throw new InvalidRequestException(
          "INVALID_LIMIT",
          INVALID_REQUEST_TYPE,
          "Invalid limit",
          "Parameter 'limit' must be an integer between 1 and 100.");
    }
    return parsed;
  }
}
