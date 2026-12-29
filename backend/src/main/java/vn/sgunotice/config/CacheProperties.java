package vn.sgunotice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.cache")
public record CacheProperties(
    boolean enabled, String host, int port, String password, int ttlSeconds, int timeoutMillis) {
  public CacheProperties {
    host = host == null ? "redis" : host;
    port = port == 0 ? 6379 : port;
    ttlSeconds = ttlSeconds == 0 ? 30 : ttlSeconds;
    timeoutMillis = timeoutMillis == 0 ? 150 : timeoutMillis;
    if (host.isBlank()
        || port < 1
        || port > 65535
        || ttlSeconds < 1
        || ttlSeconds > 60
        || timeoutMillis < 10
        || timeoutMillis > 500) throw new IllegalArgumentException("Invalid cache configuration");
  }

  @Override
  public String toString() {
    return "CacheProperties[redacted]";
  }
}
