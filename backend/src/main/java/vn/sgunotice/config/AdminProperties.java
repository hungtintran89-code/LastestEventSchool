package vn.sgunotice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.admin")
public record AdminProperties(boolean enabled, String username, String passwordHash) {
  @Override
  public String toString() {
    return "AdminProperties[credentials redacted]";
  }
}
