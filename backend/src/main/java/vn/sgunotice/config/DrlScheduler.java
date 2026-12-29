package vn.sgunotice.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.scheduling.annotation.*;
import vn.sgunotice.service.DrlService;

@Configuration
@Profile("!foundation")
@EnableScheduling
@ConditionalOnProperty(name = "app.drl.enabled", havingValue = "true")
public class DrlScheduler {
  private final DrlService service;

  public DrlScheduler(DrlService service) {
    this.service = service;
  }

  @Scheduled(fixedDelay = 15000, initialDelay = 2000)
  public void classifyPending() {
    try {
      service.processBatch();
    } catch (RuntimeException e) {
      org.slf4j.LoggerFactory.getLogger(DrlScheduler.class)
          .warn("DRL classification deferred; will retry next sweep");
    }
  }
}
