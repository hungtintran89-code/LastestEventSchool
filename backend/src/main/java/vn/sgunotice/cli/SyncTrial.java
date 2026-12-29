package vn.sgunotice.cli;

import java.net.URI;
import java.time.*;
import java.util.*;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import tools.jackson.databind.json.JsonMapper;
import vn.sgunotice.Application;
import vn.sgunotice.crawler.model.*;
import vn.sgunotice.dto.*;
import vn.sgunotice.repository.*;
import vn.sgunotice.service.*;

/** Dedicated opt-in CLI, never scheduled or exposed as an HTTP endpoint. Three approved sources. */
public final class SyncTrial {
  private SyncTrial() {}

  public static void main(String[] args) {
    try (var app =
        new SpringApplicationBuilder(Application.class)
            .web(WebApplicationType.NONE)
            .profiles("prod", "data")
            .run(
                "--app.sync.enabled=false",
                "--app.sync.spool-dir=/tmp/m05-spool",
                "--app.admin.enabled=false")) {
      var admin = app.getBean(SourceAdminService.class);
      var sync = app.getBean(SyncService.class);
      var store = app.getBean(SyncStore.class);
      var data = app.getBean(SyncDataRepository.class);
      var json = app.getBean(JsonMapper.class);
      var faculty = admin.faculty(null, "sgu-cntt", "Công nghệ thông tin", "local-trial");
      List<AdminSourceInput> inputs =
          List.of(
              new AdminSourceInput(
                  "Trường Đại học Sài Gòn",
                  SourceKind.FACEBOOK_PAGE,
                  URI.create("https://www.facebook.com/TruongDaihocSaiGon.SGU"),
                  true,
                  List.of()),
              new AdminSourceInput(
                  "Tuổi trẻ khoa Công nghệ thông tin SGU",
                  SourceKind.FACEBOOK_PAGE,
                  URI.create("https://www.facebook.com/TuoitrekhoaCongngheThongtinSGU"),
                  false,
                  List.of(faculty.id())),
              new AdminSourceInput(
                  "Công tác sinh viên SGU",
                  SourceKind.WEBSITE,
                  URI.create("https://ctsv.sgu.edu.vn/"),
                  true,
                  List.of()));
      List<Map<String, Object>> exports = new ArrayList<>();
      for (var input : inputs) {
        var source = admin.create(input, "local-trial");
        source = admin.enabled(source.id(), true, source.version(), "local-trial");
        var first = sync.run(source.id(), false);
        UUID id = source.id();
        var posts =
            store
                .read()
                .query(
                    "SELECT external_id FROM announcements WHERE source_id=? ORDER BY coalesce(published_at,first_seen_at) DESC,id DESC",
                    (r, n) -> data.find(store.read(), id, r.getString(1)).post(),
                    id);
        exports.add(
            Map.of(
                "name",
                source.name(),
                "url",
                source.url(),
                "runs",
                List.of(first),
                "posts",
                posts));
      }
      System.out.println(
          "M05_TRIAL_RESULT="
              + json.writeValueAsString(
                  Map.of(
                      "schemaVersion",
                      1,
                      "fetchedAt",
                      Instant.now(),
                      "sources",
                      exports,
                      "outboxCount",
                      store
                          .read()
                          .queryForObject(
                              "SELECT count(*) FROM notification_outbox", Integer.class))));
    }
  }
}
