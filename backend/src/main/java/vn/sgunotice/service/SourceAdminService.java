package vn.sgunotice.service;

import java.net.URI;
import java.time.Clock;
import java.util.*;
import java.util.concurrent.Semaphore;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import vn.sgunotice.crawler.facebook.FacebookPageAddress;
import vn.sgunotice.crawler.model.SourceKind;
import vn.sgunotice.crawler.spi.SourceAccessException;
import vn.sgunotice.crawler.website.SguWebsiteAdapter;
import vn.sgunotice.dto.*;
import vn.sgunotice.repository.AdminCatalogRepository;
import vn.sgunotice.repository.SyncStore;

@Service
@Profile("!foundation")
public class SourceAdminService {
  private final SyncStore store;
  private final SourceGateway gateway;
  private final Clock clock;
  private final PublicReadCache cache;
  private final AdminCatalogRepository catalog;
  private final Semaphore inspections = new Semaphore(1);

  public SourceAdminService(
      SyncStore store,
      SourceGateway gateway,
      Clock clock,
      PublicReadCache cache,
      AdminCatalogRepository catalog) {
    this.store = store;
    this.gateway = gateway;
    this.clock = clock;
    this.cache = cache;
    this.catalog = catalog;
  }

  public List<SourceConfiguration> list() {
    return store.sources().stream().map(s -> store.source(s.id())).toList();
  }

  public List<FacultyView> faculties() {
    return catalog.faculties();
  }

  public FacultyView faculty(UUID id, String key, String name, String actor) {
    if (key == null || !key.matches("[a-z0-9][a-z0-9-]{0,63}"))
      throw new OperationException(400, "INVALID_FACULTY_KEY");
    name = text(name);
    UUID lock =
        id == null
            ? UUID.nameUUIDFromBytes(
                ("faculty:" + key).getBytes(java.nio.charset.StandardCharsets.UTF_8))
            : id;
    try (var session = locked(lock)) {
      String finalName = name;
      var view =
          session.transaction(j -> {
            UUID actual = id;
            if (actual == null) {
              actual = catalog.facultyId(j, key);
              if (actual == null) actual = UUID.randomUUID();
            } else if (!catalog.facultyExists(j, actual))
              throw new OperationException(404, "FACULTY_NOT_FOUND");
            catalog.saveFaculty(j, actual, key, finalName);
            audit(j, actor, "SAVE_FACULTY", actual, "SAVED");
            return new FacultyView(actual, key, finalName);
          });
      cache.invalidate();
      return view;
    } catch (DataIntegrityViolationException e) {
      throw new OperationException(409, "DUPLICATE_FACULTY");
    }
  }

  public void deleteFaculty(UUID id, String actor) {
    try (var session = locked(id)) {
      session.transaction(j -> {
        if (!catalog.facultyExists(j, id)) throw new OperationException(404, "FACULTY_NOT_FOUND");
        if (catalog.countSourcesForFaculty(j, id) > 0)
          throw new OperationException(409, "FACULTY_IN_USE");
        catalog.deleteFaculty(j, id);
        audit(j, actor, "DELETE_FACULTY", id, "DELETED");
        return null;
      });
      cache.invalidate();
    }
  }

  public SourceGateway.Inspection preview(AdminSourceInput input) {
    // Reading a sample verifies the remote source; audience is required only when saving it.
    validateAddress(input);
    if (!inspections.tryAcquire()) throw new OperationException(409, "INSPECTION_BUSY");
    try {
      return gateway.inspect(input.kind(), input.url());
    } catch (SourceAccessException e) {
      throw new OperationException(422, "SOURCE_" + e.code().name());
    } finally {
      inspections.release();
    }
  }

  public SourceConfiguration create(AdminSourceInput input, String actor) {
    validate(input);
    var preview = preview(input);
    String key =
        input.kind() == SourceKind.FACEBOOK_PAGE
            ? "fb:" + preview.externalId()
            : "web:" + preview.url().getHost();
    UUID lock = UUID.nameUUIDFromBytes(key.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    try (var session = locked(lock)) {
      UUID id =
          session.transaction(j -> {
            var existing =
                catalog.duplicates(j, key, input.kind(), preview.externalId(), preview.url());
            if (!existing.isEmpty()) return existing.getFirst();
            UUID created = UUID.randomUUID();
            catalog.insertSource(
                j,
                created,
                key,
                text(input.name()),
                input.kind(),
                preview.url(),
                input.universityWide(),
                preview.externalId(),
                clock.instant());
            associations(j, created, input);
            audit(j, actor, "CREATE_SOURCE", created, "VALIDATED_DISABLED");
            return created;
          });
      cache.invalidate();
      return store.source(id);
    } catch (DataIntegrityViolationException e) {
      throw new OperationException(409, "SOURCE_CONFLICT");
    }
  }

  public SourceConfiguration update(UUID id, AdminSourceInput input, long version, String actor) {
    validate(input);
    try (var session = locked(id)) {
      session.transaction(j -> {
        var old = required(SyncStore.source(j, id));
        if (old.version() != version) throw new OperationException(409, "STALE_CONFIGURATION");
        URI url = normalize(input.kind(), input.url());
        if (old.kind() != input.kind() || !normalize(old.kind(), old.url()).equals(url))
          throw new OperationException(409, "SOURCE_IDENTITY_IMMUTABLE");
        catalog.updateSource(j, id, text(input.name()), input.universityWide());
        associations(j, id, input);
        audit(j, actor, "UPDATE_SOURCE", id, "SAVED");
        return null;
      });
      cache.invalidate();
      return store.source(id);
    }
  }

  public SourceConfiguration validateExisting(UUID id, String actor) {
    var old = required(store.source(id));
    var preview =
        preview(
            new AdminSourceInput(
                old.name(), old.kind(), old.url(), old.universityWide(), old.facultyIds()));
    try (var session = locked(id)) {
      session.transaction(j -> {
        var current = required(SyncStore.source(j, id));
        if (current.version() != old.version())
          throw new OperationException(409, "STALE_CONFIGURATION");
        if (current.externalProviderId() != null
            && !current.externalProviderId().equals(preview.externalId()))
          throw new OperationException(409, "SOURCE_IDENTITY_CHANGED");
        catalog.validated(j, id, preview.externalId(), clock.instant());
        audit(j, actor, "VALIDATE_SOURCE", id, "VALIDATED");
        return null;
      });
      cache.invalidate();
      return store.source(id);
    } catch (DataIntegrityViolationException e) {
      throw new OperationException(409, "SOURCE_CONFLICT");
    }
  }

  public SourceConfiguration enabled(UUID id, boolean enabled, long version, String actor) {
    try (var session = locked(id)) {
      session.transaction(j -> {
        var s = required(SyncStore.source(j, id));
        if (s.version() != version) throw new OperationException(409, "STALE_CONFIGURATION");
        if (enabled && s.validatedAt() == null)
          throw new OperationException(409, "SOURCE_NOT_VALIDATED");
        if (enabled && !s.universityWide() && s.facultyIds().isEmpty())
          throw new OperationException(409, "SOURCE_WITHOUT_AUDIENCE");
        catalog.enabled(j, id, enabled);
        audit(j, actor, enabled ? "ENABLE_SOURCE" : "DISABLE_SOURCE", id, "SAVED");
        return null;
      });
      cache.invalidate();
      return store.source(id);
    }
  }

  public void deleteSource(UUID id, long version, String actor) {
    try (var session = locked(id)) {
      session.transaction(j -> {
        var s = required(SyncStore.source(j, id));
        if (s.version() != version) throw new OperationException(409, "STALE_CONFIGURATION");
        catalog.deleteSourceCascade(j, id);
        audit(j, actor, "DELETE_SOURCE", id, "DELETED");
        return null;
      });
      cache.invalidate();
    }
  }

  public List<AdminRunView> runs(UUID id) {
    required(store.source(id));
    return catalog.runs(id);
  }

  public Map<String, Object> checkpoint(UUID id) {
    required(store.source(id));
    return catalog.checkpoint(id);
  }

  private void audit(JdbcTemplate j, String actor, String action, UUID id, String code) {
    catalog.audit(j, actor, action, id, code);
  }

  private SyncStore.Session locked(UUID id) {
    var s = store.acquire(id);
    if (s == null) throw new OperationException(409, "SOURCE_BUSY");
    return s;
  }

  private static SourceConfiguration required(SourceConfiguration s) {
    if (s == null) throw new OperationException(404, "SOURCE_NOT_FOUND");
    return s;
  }

  private static String text(String v) {
    if (v == null || v.isBlank() || v.length() > 300 || v.chars().anyMatch(c -> c < 32 || c == 127))
      throw new OperationException(400, "INVALID_NAME");
    return v.trim();
  }

  private static void validate(AdminSourceInput i) {
    validateAddress(i);
    if (i.universityWide() && !i.facultyIds().isEmpty()
        || !i.universityWide() && i.facultyIds().isEmpty())
      throw new OperationException(400, "INVALID_SOURCE_AUDIENCE");
  }

  private static void validateAddress(AdminSourceInput i) {
    if (i == null
        || i.kind() == null
        || i.url() == null
        || i.facultyIds() == null
        || i.facultyIds().size() > 100
        || i.facultyIds().stream().anyMatch(Objects::isNull))
      throw new OperationException(400, "INVALID_SOURCE");
    text(i.name());
    normalize(i.kind(), i.url());
  }

  private static URI normalize(SourceKind kind, URI input) {
    try {
      if (kind == SourceKind.FACEBOOK_PAGE) return FacebookPageAddress.parse(input).url();
      SguWebsiteAdapter.validateSite(input);
      if (input.getQuery() != null || !Set.of("/", "/site/").contains(input.getPath()))
        throw new OperationException(422, "UNSUPPORTED_WEBSITE");
      return input;
    } catch (SourceAccessException | IllegalArgumentException e) {
      throw new OperationException(422, "UNSUPPORTED_SOURCE_URL");
    }
  }

  private void associations(JdbcTemplate j, UUID id, AdminSourceInput input) {
    for (UUID f : new LinkedHashSet<>(input.facultyIds())) {
      if (!catalog.facultyExists(j, f)) throw new OperationException(400, "UNKNOWN_FACULTY");
      catalog.bind(j, id, f);
    }
  }
}
