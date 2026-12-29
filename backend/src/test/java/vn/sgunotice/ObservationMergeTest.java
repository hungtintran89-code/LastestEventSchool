package vn.sgunotice;

import static org.assertj.core.api.Assertions.*;

import java.net.URI;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import vn.sgunotice.crawler.model.*;
import vn.sgunotice.dto.StoredObservation;
import vn.sgunotice.service.ObservationMerge;

class ObservationMergeTest {
  SourcePost post(String content, ContentState state, Instant observed, String mediaUrl) {
    return new SourcePost(
        "9",
        URI.create("https://www.facebook.com/222/posts/9"),
        null,
        content,
        state,
        Instant.EPOCH,
        observed,
        mediaUrl == null
            ? List.of()
            : List.of(
                new MediaReference(URI.create(mediaUrl), MediaReference.Kind.IMAGE, "image")));
  }

  @Test
  void signedMediaUrlRotationIsTechnicalButChangedImageIsARevision() {
    var a =
        post(
            "text",
            ContentState.PRESENT,
            Instant.EPOCH,
            "https://scontent-one.fbcdn.net/image.jpg?oh=one");
    var b =
        post(
            "text",
            ContentState.PRESENT,
            Instant.EPOCH.plusSeconds(1),
            "https://scontent-two.fbcdn.net/image.jpg?oh=two");
    assertThat(ObservationMerge.semanticChange(a, b)).isFalse();
    assertThat(
            ObservationMerge.semanticChange(
                a,
                post(
                    "text",
                    ContentState.PRESENT,
                    Instant.EPOCH,
                    "https://scontent-one.fbcdn.net/another.jpg?oh=one")))
        .isTrue();
  }

  @Test
  void olderOrPartialObservationsCannotReplaceAFullCaption() {
    var old = post("complete text", ContentState.PRESENT, Instant.EPOCH.plusSeconds(20), null);
    var stored =
        new StoredObservation(UUID.randomUUID(), old, ObservationMerge.hash(old), Instant.EPOCH);
    assertThat(
            ObservationMerge.merge(
                stored, post("old value", ContentState.PRESENT, Instant.EPOCH, null)))
        .isEqualTo(old);
    assertThat(
            ObservationMerge.merge(
                    stored,
                    post("complete", ContentState.PARTIAL, Instant.EPOCH.plusSeconds(30), null))
                .content())
        .isEqualTo("complete text");
  }
}
