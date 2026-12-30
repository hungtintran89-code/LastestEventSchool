package vn.sgunotice.service;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import redis.clients.jedis.DefaultJedisClientConfig;
import redis.clients.jedis.HostAndPort;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.RedisProtocol;
import tools.jackson.databind.json.JsonMapper;
import vn.sgunotice.config.CacheProperties;

/**
 * Short-lived JSON only. Redis failures never replace a successful PostgreSQL read with an error.
 */
@Service
@Profile("!foundation")
public class PublicReadCache {
  private final CacheProperties props;
  private final JsonMapper mapper;
  private final String instance = UUID.randomUUID().toString();
  private final AtomicLong localEpoch = new AtomicLong(), retryAt = new AtomicLong();
  private static final String EPOCH = "sgu:cache:epoch:v1";

  public PublicReadCache(CacheProperties props, JsonMapper mapper) {
    this.props = props;
    this.mapper = mapper;
  }

  public <T> T get(String logical, Class<T> type, Supplier<T> load) {
    if (!available() || logical.length() > 5000) return load.get();
    String key = null;
    try (var redis = connect()) {
      String epoch = redis.get(EPOCH);
      key =
          "sgu:read:v1:"
              + instance
              + ":"
              + localEpoch.get()
              + ":"
              + (epoch == null ? "0" : epoch)
              + ":"
              + digest(logical);
      String value = redis.get(key);
      if (value != null && value.length() <= 1048576) return mapper.readValue(value, type);
    } catch (RuntimeException ex) {
      failed();
    }
    T result = load.get(); // Do not catch/cache DB failures, including failed transactions.
    if (key != null && available()) {
      try (var redis = connect()) {
        String json = mapper.writeValueAsString(result);
        if (json.length() <= 1048576) redis.setex(key, props.ttlSeconds(), json);
      } catch (RuntimeException ex) {
        failed();
      }
    }
    return result;
  }

  public void invalidate() {
    localEpoch.incrementAndGet();
    if (available())
      try (var redis = connect()) {
        redis.incr(EPOCH);
      } catch (RuntimeException ex) {
        failed();
      }
  }

  private boolean available() {
    return props.enabled() && System.nanoTime() >= retryAt.get();
  }

  private void failed() {
    retryAt.set(System.nanoTime() + java.time.Duration.ofSeconds(3).toNanos());
  }

  private Jedis connect() {
    var cfg =
        DefaultJedisClientConfig.builder()
            .protocol(RedisProtocol.RESP2)
            .connectionTimeoutMillis(props.timeoutMillis())
            .socketTimeoutMillis(props.timeoutMillis());
    if (props.password() != null && !props.password().isEmpty()) {
      cfg.password(props.password());
    }
    return new Jedis(new HostAndPort(props.host(), props.port()), cfg.build());
  }

  private static String digest(String text) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 unavailable");
    }
  }
}
