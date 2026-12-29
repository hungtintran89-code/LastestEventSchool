package vn.sgunotice.config;

import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties({
  AppProperties.class,
  SyncProperties.class,
  AdminProperties.class,
  CacheProperties.class,
  TelegramProperties.class,
  MailProperties.class,
  DrlAiProperties.class
})
public class ClockConfig {
  @Bean
  Clock systemUtcClock() {
    return Clock.systemUTC();
  }
}
