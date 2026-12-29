package vn.sgunotice.crawler.spi;

import vn.sgunotice.crawler.model.SourceKind;

/**
 * Fetches one response boundary. Persistence, K0, scheduling and notifications belong to backend.
 */
public interface SourceAdapter {
  SourceKind kind();

  SourcePage fetch(SourceRequest request) throws SourceAccessException;
}
