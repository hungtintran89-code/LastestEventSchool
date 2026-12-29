package vn.sgunotice.dto;

import java.net.URI;
import java.util.List;
import java.util.UUID;
import vn.sgunotice.crawler.model.SourceKind;

/** URL identity is immutable after creation. Updating a Page creates a new source. */
public record AdminSourceInput(
    String name, SourceKind kind, URI url, boolean universityWide, List<UUID> facultyIds) {}
