package vn.sgunotice.dto;

import java.net.URI;
import java.time.Instant;
import java.util.*;
import vn.sgunotice.crawler.model.SourceKind;

/** Admin-only source configuration. No secrets, raw source response or cursor. */
public record SourceConfiguration(
    UUID id,
    String key,
    String name,
    SourceKind kind,
    URI url,
    boolean enabled,
    boolean universityWide,
    List<UUID> facultyIds,
    String externalProviderId,
    Instant validatedAt,
    long version) {
  public SourceConfiguration {
    facultyIds = List.copyOf(facultyIds);
  }
}
