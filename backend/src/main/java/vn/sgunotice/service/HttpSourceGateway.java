package vn.sgunotice.service;

import java.net.URI;
import java.time.*;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import vn.sgunotice.config.SyncProperties;
import vn.sgunotice.crawler.facebook.*;
import vn.sgunotice.crawler.model.*;
import vn.sgunotice.crawler.spi.*;
import vn.sgunotice.crawler.transport.SafeHttpTransport;
import vn.sgunotice.crawler.website.SguWebsiteAdapter;
import vn.sgunotice.dto.SourceConfiguration;

@Service
@Profile("!foundation")
public class HttpSourceGateway implements SourceGateway {
  private final SyncProperties properties;
  private final Clock clock;

  public HttpSourceGateway(SyncProperties properties, Clock clock) {
    this.properties = properties;
    this.clock = clock;
  }

  public Inspection inspect(SourceKind kind, URI input) throws SourceAccessException {
    URI url = input;
    String externalId = null;
    try (var http = new SafeHttpTransport(8, Duration.ofSeconds(50))) {
      if (kind == SourceKind.FACEBOOK_PAGE) {
        var address = FacebookPageAddress.parse(input);
        url = address.url();
        externalId = FacebookAdapter.resolvePageId(http, address);
      } else {
        SguWebsiteAdapter.validateSite(input);
        if (input.getQuery() != null
            || (!input.getPath().equals("/") && !input.getPath().equals("/site/")))
          throw new SourceAccessException(SourceAccessException.Code.INVALID_RESPONSE);
      }
      SourceAdapter adapter =
          kind == SourceKind.FACEBOOK_PAGE
              ? new FacebookAdapter(http, clock, properties.facebookDocumentId(), true)
              : new SguWebsiteAdapter(http, clock);
      List<SourcePost> posts = new ArrayList<>();
      Set<String> ids = new HashSet<>(), warnings = new LinkedHashSet<>();
      String cursor = null;
      for (int i = 0; i < 2; i++) {
        var page =
            adapter.fetch(new SourceRequest(UUID.randomUUID(), kind, url, cursor, 5, externalId));
        for (var post : page.posts()) if (ids.add(post.externalId())) posts.add(post);
        warnings.addAll(page.warningCodes());
        cursor = page.nextCursor();
        if (posts.size() >= 5 || cursor == null || page.boundary() == SourcePage.Boundary.UNKNOWN)
          break;
      }
      if (posts.isEmpty()) warnings.add("EMPTY_SOURCE_WINDOW");
      return new Inspection(url, externalId, posts, new ArrayList<>(warnings));
    }
  }

  public Session open(SourceConfiguration source) throws SourceAccessException {
    if (source.validatedAt() == null
        || (source.kind() == SourceKind.FACEBOOK_PAGE && source.externalProviderId() == null))
      throw new SourceAccessException(SourceAccessException.Code.INVALID_RESPONSE);
    SafeHttpTransport http =
        new SafeHttpTransport(properties.maxHttpRequests(), properties.maxDuration());
    SourceAdapter adapter =
        source.kind() == SourceKind.FACEBOOK_PAGE
            ? new FacebookAdapter(http, clock, properties.facebookDocumentId(), true)
            : new SguWebsiteAdapter(http, clock);
    return new Session() {
      public SourcePage fetch(String cursor) throws SourceAccessException {
        return adapter.fetch(
            new SourceRequest(
                source.id(), source.kind(), source.url(), cursor, 5, source.externalProviderId()));
      }

      public void close() {
        http.close();
      }
    };
  }
}
