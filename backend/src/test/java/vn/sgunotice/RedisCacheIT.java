package vn.sgunotice;

import static org.assertj.core.api.Assertions.*;

import java.io.*;
import java.net.*;
import java.time.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import tools.jackson.databind.json.JsonMapper;
import vn.sgunotice.config.CacheProperties;
import vn.sgunotice.service.PublicReadCache;

@EnabledIfEnvironmentVariable(named = "REDIS_TEST_HOST", matches = ".+")
class RedisCacheIT {
  public record Value(String text) {}

  @Test
  void realRedisHitInvalidateTtlAndFailedDatabaseAreCorrect() throws Exception {
    var cache =
        new PublicReadCache(
            new CacheProperties(true, System.getenv("REDIS_TEST_HOST"), 6379, null, 1, 150),
            JsonMapper.builder().build());
    AtomicInteger loads = new AtomicInteger();
    java.util.function.Supplier<Value> load = () -> new Value("value-" + loads.incrementAndGet());
    assertThat(cache.get("same", Value.class, load).text()).isEqualTo("value-1");
    assertThat(cache.get("same", Value.class, load).text()).isEqualTo("value-1");
    assertThat(loads).hasValue(1);
    cache.invalidate();
    assertThat(cache.get("same", Value.class, load).text()).isEqualTo("value-2");
    Thread.sleep(1200);
    assertThat(cache.get("same", Value.class, load).text()).isEqualTo("value-3");
    assertThatThrownBy(() ->
            cache.get(
                "db-failed",
                Value.class,
                () -> {
                  throw new IllegalStateException("Synthetic DB outage");
                }))
        .isInstanceOf(IllegalStateException.class);
    assertThat(cache.get("db-failed", Value.class, () -> new Value("recovered")).text())
        .isEqualTo("recovered");
  }

  @Test
  void redisDisconnectFailsOpenAndSameCacheRecoversAfterCooldown() throws Exception {
    try (var proxy = new RedisProxy(System.getenv("REDIS_TEST_HOST"))) {
      var cache =
          new PublicReadCache(
              new CacheProperties(true, "127.0.0.1", proxy.port(), null, 30, 100),
              JsonMapper.builder().build());
      AtomicInteger loads = new AtomicInteger();
      java.util.function.Supplier<Value> load = () -> new Value("value-" + loads.incrementAndGet());
      assertThat(cache.get("a", Value.class, load).text()).isEqualTo("value-1");
      assertThat(cache.get("a", Value.class, load).text()).isEqualTo("value-1");
      proxy.up.set(false);
      long start = System.nanoTime();
      assertThat(cache.get("b", Value.class, load).text()).isEqualTo("value-2");
      assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(2));
      assertThat(cache.get("b", Value.class, load).text()).isEqualTo("value-3");
      proxy.up.set(true);
      Thread.sleep(3200);
      assertThat(cache.get("c", Value.class, load).text()).isEqualTo("value-4");
      assertThat(cache.get("c", Value.class, load).text()).isEqualTo("value-4");
    }
  }

  /** Real TCP failure injection; the JVM never receives Docker control or a host port. */
  static class RedisProxy implements AutoCloseable {
    final AtomicBoolean up = new AtomicBoolean(true), closed = new AtomicBoolean();
    final ServerSocket server;
    final ExecutorService workers = Executors.newVirtualThreadPerTaskExecutor();
    final String upstream;

    RedisProxy(String host) throws IOException {
      upstream = host;
      server = new ServerSocket(0, 20, InetAddress.getLoopbackAddress());
      workers.submit(() -> {
        while (!closed.get())
          try {
            Socket s = server.accept();
            workers.submit(() -> forward(s));
          } catch (IOException e) {
            if (!closed.get()) throw new UncheckedIOException(e);
          }
      });
    }

    int port() {
      return server.getLocalPort();
    }

    void forward(Socket incoming) {
      try (incoming) {
        if (!up.get()) return;
        try (Socket target = new Socket(upstream, 6379)) {
          target.setSoTimeout(3000);
          incoming.setSoTimeout(3000);
          Future<?> back =
              workers.submit(() -> {
                try {
                  target.getInputStream().transferTo(incoming.getOutputStream());
                } catch (IOException ignored) {
                }
              });
          try {
            incoming.getInputStream().transferTo(target.getOutputStream());
          } finally {
            back.cancel(true);
          }
        }
      } catch (IOException ignored) {
      }
    }

    public void close() throws IOException {
      closed.set(true);
      server.close();
      workers.shutdownNow();
    }
  }
}
