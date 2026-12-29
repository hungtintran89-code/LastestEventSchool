package vn.sgunotice.config;

import java.nio.file.Path;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;
import vn.sgunotice.dto.ImportReport;
import vn.sgunotice.service.ArchiveImportService;

/**
 * Explicit one-shot CLI runner for archive import. Disabled by default so normal web startup never
 * imports files automatically.
 */
@Component
@Profile("!foundation")
@ConditionalOnProperty(prefix = "app.archive-import", name = "enabled", havingValue = "true")
public class ArchiveImportRunner implements ApplicationRunner {
  private static final Logger LOG = LoggerFactory.getLogger(ArchiveImportRunner.class);

  private final AppProperties properties;
  private final ArchiveImportService importService;
  private final JsonMapper jsonMapper;

  public ArchiveImportRunner(
      AppProperties properties, ArchiveImportService importService, JsonMapper jsonMapper) {
    this.properties = properties;
    this.importService = importService;
    this.jsonMapper = jsonMapper;
  }

  @Override
  public void run(ApplicationArguments args) {
    AppProperties.ImportProps cfg = properties.archiveImport();
    if (cfg.archivePath() == null || cfg.archivePath().isBlank()) {
      throw new IllegalArgumentException(
          "app.archive-import.archive-path is required when archive import is enabled");
    }
    Path baseDir =
        (cfg.allowedBaseDir() == null || cfg.allowedBaseDir().isBlank())
            ? null
            : Path.of(cfg.allowedBaseDir());
    ImportReport report =
        importService.importFile(Path.of(cfg.archivePath()), cfg.dryRun(), baseDir);
    String summary = jsonMapper.writeValueAsString(report);
    LOG.info("Archive import finished: {}", summary);
    System.out.println(summary);
  }
}
