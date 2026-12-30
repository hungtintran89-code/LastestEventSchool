package vn.sgunotice;

import static org.assertj.core.api.Assertions.*;

import java.net.URI;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import vn.sgunotice.config.SyncScheduler;
import vn.sgunotice.crawler.model.SourceKind;
import vn.sgunotice.dto.AdminSourceInput;
import vn.sgunotice.service.*;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.NONE,
    properties = {"app.sync.enabled=true", "app.sync.spool-dir=/tmp/m05-scheduler-it"})
@ActiveProfiles("data")
@Import(SyncTestConfiguration.class)
@DirtiesContext
class SyncSchedulerIT {
  @Autowired SyncScheduler scheduler;
  @Autowired SourceAdminService admin;
  @Autowired SyncService sync;
  @Autowired JdbcTemplate jdbc;
  @Autowired SyncTestConfiguration.FakeGateway fake;

  @Test
  void realScheduledCoordinatorRunsOnlyTwoAtATimeAndAdvancesNextDue() throws Exception {
    jdbc.execute(
        "TRUNCATE processed_sync_batches,sync_cycle_posts,admin_audit_events,notification_outbox,notification_policies,source_checkpoints,crawl_runs,announcement_revisions,announcements,source_faculties,sources,faculties CASCADE");
    List<UUID> ids = new ArrayList<>();
    for (String name : List.of("SchedulerOne", "SchedulerTwo", "SchedulerThree")) {
      var s =
          admin.create(
              new AdminSourceInput(
                  name,
                  SourceKind.FACEBOOK_PAGE,
                  URI.create("https://www.facebook.com/" + name),
                  true,
                  List.of()),
              "test");
      admin.enabled(s.id(), true, s.version(), "test");
      ids.add(s.id());
    }
    fake.calls.set(0);
    CountDownLatch entered = new CountDownLatch(2), release = new CountDownLatch(1);
    fake.fetch =
        c -> {
          entered.countDown();
          try {
            if (!release.await(10, TimeUnit.SECONDS))
              throw new AssertionError("Worker not released");
          } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError(e);
          }
          return fake.page(6, 1, null);
        };
    scheduler.sweep();
    assertThat(entered.await(10, TimeUnit.SECONDS)).isTrue();
    try {
      scheduler.sweep();
      assertThat(fake.calls).hasValue(2);
      assertThatThrownBy(() -> sync.run(ids.getLast(), false)).hasMessage("SYNC_CAPACITY_BUSY");
    } finally {
      release.countDown();
    }
    awaitRuns(2);
    fake.fetch = c -> fake.page(6, 1, null);
    scheduler.sweep();
    awaitRuns(3);
    assertThat(sync.due()).isEmpty();
    assertThat(jdbc.queryForObject("SELECT count(*) FROM announcements", Integer.class))
        .isEqualTo(18);
  }

  void awaitRuns(int expected) throws Exception {
    for (int i = 0; i < 100; i++) {
      if (jdbc.queryForObject(
              "SELECT count(*) FROM crawl_runs WHERE status='SUCCESS'", Integer.class)
          == expected) {
        Thread.sleep(50);
        return;
      }
      Thread.sleep(50);
    }
    throw new AssertionError("Scheduled runs did not complete");
  }
}
