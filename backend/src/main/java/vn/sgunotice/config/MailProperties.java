package vn.sgunotice.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Outbound SMTP email settings (D-28). Password is never logged or serialized. */
@ConfigurationProperties(prefix = "app.mail")
public record MailProperties(
    boolean enabled,
    String host,
    int port,
    String username,
    String password,
    String fromAddress,
    String fromName,
    boolean startTls,
    boolean ssl,
    String publicBaseUrl,
    Duration connectTimeout,
    Duration socketTimeout) {
  public MailProperties {
    host = (host == null || host.isBlank()) ? null : host.trim();
    port = port == 0 ? 587 : port;
    if (port < 1 || port > 65535) {
      throw new IllegalArgumentException("SMTP port must be 1..65535");
    }
    username = (username == null || username.isBlank()) ? null : username.trim();
    password = (password == null || password.isBlank()) ? null : password;
    fromAddress = (fromAddress == null || fromAddress.isBlank()) ? null : fromAddress.trim();
    fromName = (fromName == null || fromName.isBlank()) ? "Bảng tin sự kiện" : fromName.trim();
    publicBaseUrl =
        (publicBaseUrl == null || publicBaseUrl.isBlank())
            ? "http://127.0.0.1:5173"
            : publicBaseUrl.trim().replaceAll("/+$", "");
    connectTimeout = connectTimeout == null ? Duration.ofSeconds(8) : connectTimeout;
    socketTimeout = socketTimeout == null ? Duration.ofSeconds(15) : socketTimeout;
  }

  public boolean isConfigured() {
    return enabled && host != null && fromAddress != null;
  }

  @Override
  public String toString() {
    return "MailProperties[enabled="
        + enabled
        + ", host="
        + (host == null ? "unset" : host)
        + ", port="
        + port
        + ", configured="
        + isConfigured()
        + "]";
  }
}
