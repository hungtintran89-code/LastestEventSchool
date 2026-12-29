package vn.sgunotice.config;

import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import vn.sgunotice.service.RuntimeSettingsService;
import vn.sgunotice.service.SubscriptionNotificationService;
import vn.sgunotice.service.TelegramOutboxService;

@Configuration
@Profile("!foundation")
@ConditionalOnWebApplication
@EnableScheduling
public class TelegramScheduler {
  private final RuntimeSettingsService settings;
  private final TelegramOutboxService channelService;
  private final SubscriptionNotificationService subscriberService;

  public TelegramScheduler(
      RuntimeSettingsService settings,
      TelegramOutboxService channelService,
      SubscriptionNotificationService subscriberService) {
    this.settings = settings;
    this.channelService = channelService;
    this.subscriberService = subscriberService;
  }

  @Scheduled(fixedDelay = 30000, initialDelay = 10000)
  public void dispatchPending() {
    if (!settings.telegram().dispatcherEnabled()) {
      return;
    }
    try {
      subscriberService.dispatchBatch();
    } catch (RuntimeException ex) {
      LoggerFactory.getLogger(TelegramScheduler.class)
          .warn("Subscriber notification sweep deferred; type={}", ex.getClass().getSimpleName());
    }
    try {
      channelService.dispatchBatch();
    } catch (RuntimeException ex) {
      LoggerFactory.getLogger(TelegramScheduler.class)
          .warn("Telegram channel outbox sweep deferred; type={}", ex.getClass().getSimpleName());
    }
  }
}
