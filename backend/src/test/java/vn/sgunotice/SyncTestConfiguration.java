package vn.sgunotice;

import java.net.URI;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.*;
import vn.sgunotice.crawler.model.*;
import vn.sgunotice.crawler.spi.*;
import vn.sgunotice.dto.SourceConfiguration;
import vn.sgunotice.service.SourceGateway;

@TestConfiguration
public class SyncTestConfiguration {
  @Bean
  @Primary
  MutableClock testClock() {
    return new MutableClock();
  }

  @Bean
  @Primary
  FakeGateway fakeGateway(MutableClock clock) {
    return new FakeGateway(clock);
  }

  public static class MutableClock extends Clock {
    volatile Instant now = Instant.parse("2026-12-29T00:00:00Z");

    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    public Clock withZone(ZoneId z) {
      return this;
    }

    public Instant instant() {
      return now;
    }

    public void advance() {
      now = now.plus(Duration.ofHours(8));
    }
  }

  public interface Fetch {
    SourcePage get(String cursor) throws SourceAccessException;
  }

  public static class FakeGateway implements SourceGateway {
    public volatile Fetch fetch;
    public final AtomicInteger calls = new AtomicInteger();
    public final MutableClock clock;

    FakeGateway(MutableClock clock) {
      this.clock = clock;
    }

    public void reset() {
      calls.set(0);
      fetch = c -> new SourcePage(List.of(), null, SourcePage.Boundary.END_REPORTED, List.of());
    }

    public Inspection inspect(SourceKind kind, URI url) {
      return new Inspection(
          url,
          kind == SourceKind.FACEBOOK_PAGE
              ? Integer.toUnsignedString(url.getPath().hashCode()) + "1"
              : null,
          List.of(post(1)),
          List.of("SOURCE_WARNING"));
    }

    public Session open(SourceConfiguration s) {
      return new Session() {
        public SourcePage fetch(String cursor) throws SourceAccessException {
          calls.incrementAndGet();
          return FakeGateway.this.fetch.get(cursor);
        }

        public void close() {}
      };
    }

    public SourcePost post(int id) {
      return new SourcePost(
          "post-" + id,
          URI.create("https://www.facebook.com/222/posts/" + id),
          null,
          "Synthetic caption " + id,
          ContentState.PRESENT,
          Instant.parse("2026-12-20T00:00:00Z").plusSeconds(id),
          clock.instant(),
          List.of());
    }

    public SourcePage page(int from, int to, String next) {
      List<SourcePost> rows = new ArrayList<>();
      for (int i = from; i >= to; i--) rows.add(post(i));
      return new SourcePage(
          rows,
          next,
          next == null ? SourcePage.Boundary.END_REPORTED : SourcePage.Boundary.MORE,
          List.of("SOURCE_WARNING"));
    }
  }
}
