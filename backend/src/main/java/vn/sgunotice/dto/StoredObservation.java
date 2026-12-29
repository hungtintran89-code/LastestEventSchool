package vn.sgunotice.dto;

import java.time.Instant;
import java.util.UUID;
import vn.sgunotice.crawler.model.SourcePost;

public record StoredObservation(UUID id, SourcePost post, String hash, Instant firstSeenAt) {}
