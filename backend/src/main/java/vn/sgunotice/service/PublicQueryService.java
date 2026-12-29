package vn.sgunotice.service;

import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import vn.sgunotice.dto.*;

@Service
@Profile("!foundation")
public class PublicQueryService {
  private final PublicReadCache cache;
  private final FeedReadService feed;
  private final SourceStatusService sources;
  private final FacultyReadService faculties;

  public PublicQueryService(
      PublicReadCache cache,
      FeedReadService feed,
      SourceStatusService sources,
      FacultyReadService faculties) {
    this.cache = cache;
    this.feed = feed;
    this.sources = sources;
    this.faculties = faculties;
  }

  public FeedPage feed(Integer limit, UUID source, UUID faculty, String cursor) {
    return cache.get(
        "feed:" + limit + ":" + source + ":" + faculty + ":" + cursor,
        FeedPage.class,
        () -> feed.listAnnouncements(limit, source, faculty, cursor));
  }

  public List<SourceView> sources(UUID faculty) {
    return List.of(
        cache.get(
            "sources:" + faculty,
            SourceView[].class,
            () -> sources.listSources(faculty).toArray(SourceView[]::new)));
  }

  public List<FacultyView> faculties() {
    return List.of(
        cache.get(
            "faculties",
            FacultyView[].class,
            () -> faculties.listFaculties().toArray(FacultyView[]::new)));
  }
}
