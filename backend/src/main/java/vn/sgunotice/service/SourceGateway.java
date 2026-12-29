package vn.sgunotice.service;

import java.net.URI;
import java.util.List;
import vn.sgunotice.crawler.model.SourceKind;
import vn.sgunotice.crawler.model.SourcePost;
import vn.sgunotice.crawler.spi.*;
import vn.sgunotice.dto.SourceConfiguration;

public interface SourceGateway {
  record Inspection(URI url, String externalId, List<SourcePost> posts, List<String> warningCodes) {
    public Inspection {
      posts = List.copyOf(posts);
      warningCodes = List.copyOf(warningCodes);
    }
  }

  Inspection inspect(SourceKind kind, URI url) throws SourceAccessException;

  Session open(SourceConfiguration source) throws SourceAccessException;

  interface Session extends AutoCloseable {
    SourcePage fetch(String cursor) throws SourceAccessException;

    void close();
  }
}
