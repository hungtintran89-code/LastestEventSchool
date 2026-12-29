package vn.sgunotice.service;

import java.util.Objects;
import vn.sgunotice.crawler.model.*;
import vn.sgunotice.dto.StoredObservation;

/** A missing field or an older/partial observation must not destroy a readable stored post. */
public final class ObservationMerge {
  private ObservationMerge() {}

  public static SourcePost merge(StoredObservation stored, SourcePost incoming) {
    if (stored == null) return incoming;
    var old = stored.post();
    if (incoming.observedAt().isBefore(old.observedAt())) return old;
    boolean preserve =
        readable(old.contentState())
            && (!readable(incoming.contentState())
                || old.contentState() == ContentState.PRESENT
                    && incoming.contentState() == ContentState.PARTIAL);
    boolean keepDate =
        incoming.publishedAt() == null
            || (old.publicationPrecision() == PublicationPrecision.SECOND
                && incoming.publicationPrecision() == PublicationPrecision.DAY);
    return new SourcePost(
        old.externalId(),
        incoming.originalUrl(),
        preserve ? old.title() : incoming.title(),
        preserve ? old.content() : incoming.content(),
        preserve ? old.contentState() : incoming.contentState(),
        keepDate ? old.publishedAt() : incoming.publishedAt(),
        incoming.observedAt(),
        incoming.media().isEmpty() ? old.media() : incoming.media(),
        keepDate ? old.publicationPrecision() : incoming.publicationPrecision());
  }

  public static boolean semanticChange(SourcePost old, SourcePost value) {
    // A canonical alias becoming numeric is a technical URL normalization, not a new revision.
    return !Objects.equals(old.title(), value.title())
        || !old.content().equals(value.content())
        || old.contentState() != value.contentState()
        || !Objects.equals(old.publishedAt(), value.publishedAt())
        || old.publicationPrecision() != value.publicationPrecision()
        || !mediaIdentity(old.media()).equals(mediaIdentity(value.media()));
  }

  private static java.util.List<String> mediaIdentity(java.util.List<MediaReference> refs) {
    return refs.stream()
        .map(m -> {
          var u = m.url();
          String host = u.getHost();
          String identity =
              host != null && host.toLowerCase(java.util.Locale.ROOT).endsWith(".fbcdn.net")
                  ? "fbcdn:" + u.getRawPath()
                  : u.toString();
          return m.kind() + "|" + identity + "|" + m.altText();
        })
        .toList();
  }

  public static String hash(SourcePost p) {
    return ContentHasher.sha256Hex(
        p.originalUrl(), p.title(), p.contentState(), p.content(), p.publishedAt(), p.media());
  }

  private static boolean readable(ContentState s) {
    return s == ContentState.PRESENT || s == ContentState.PARTIAL;
  }
}
