package vn.sgunotice.service;

import java.net.URI;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import vn.sgunotice.config.AppProperties;
import vn.sgunotice.crawler.model.SourcePost;
import vn.sgunotice.dto.PublicConfig;

@Service
@Profile("!foundation")
public class PublicConfigService {
  private final AppProperties properties;

  public PublicConfigService(AppProperties properties) {
    this.properties = properties;
  }

  public PublicConfig getPublicConfig() {
    AppProperties.PublicConfigProps cfg = properties.publicConfig();
    URI channelUrl = null;
    if (cfg.telegramEnabled()) {
      if (cfg.telegramChannelUrl() == null) {
        throw new IllegalStateException(
            "Telegram channel URL is required when Telegram is enabled");
      }
      channelUrl = URI.create(cfg.telegramChannelUrl());
      SourcePost.requireHttps(channelUrl);
    }
    return new PublicConfig(cfg.facultyKey(), cfg.facultyName(), cfg.telegramEnabled(), channelUrl);
  }
}
