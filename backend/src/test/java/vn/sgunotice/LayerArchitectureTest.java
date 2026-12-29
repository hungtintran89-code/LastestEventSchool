package vn.sgunotice;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import vn.sgunotice.controller.ApiExceptionHandler;
import vn.sgunotice.dto.ProblemView;

/** Enforces D-18 classic 3-layer separation and verifies safe exception translation. */
class LayerArchitectureTest {
  private static final Pattern IMPORT_LINE =
      Pattern.compile("^\\s*import\\s+([\\w.]+)\\s*;", Pattern.MULTILINE);

  @Test
  void threeLayerPackageBoundariesAreNeverViolated() throws Exception {
    Path base = Path.of("src/main/java/vn/sgunotice");
    assertThat(base).exists();

    List<String> violations = new ArrayList<>();
    checkForbiddenImports(
        base.resolve("controller"),
        List.of("vn.sgunotice.repository.", "vn.sgunotice.entity."),
        violations);
    checkForbiddenImports(
        base.resolve("dto"),
        List.of(
            "vn.sgunotice.entity.",
            "vn.sgunotice.repository.",
            "vn.sgunotice.service.",
            "vn.sgunotice.controller."),
        violations);
    checkForbiddenImports(
        base.resolve("entity"),
        List.of(
            "vn.sgunotice.controller.",
            "vn.sgunotice.service.",
            "vn.sgunotice.repository.",
            "vn.sgunotice.dto."),
        violations);
    checkForbiddenImports(
        base.resolve("repository"),
        List.of("vn.sgunotice.controller.", "vn.sgunotice.service."),
        violations);

    assertThat(violations).as("3-layer package boundary violations").isEmpty();
  }

  @Test
  void storageExceptionHandlerReturnsSafe503WithoutLeakingSqlOrCredentials() {
    ApiExceptionHandler handler = new ApiExceptionHandler();
    DataAccessResourceFailureException sensitive =
        new DataAccessResourceFailureException(
            "FATAL: password authentication failed for user m02_test at jdbc:postgresql://10.0.0.5:5432/secretdb SELECT * FROM announcements");

    ResponseEntity<ProblemView> response = handler.handleStorageUnavailable(sensitive);
    assertThat(response.getStatusCode().value()).isEqualTo(503);
    assertThat(response.getHeaders().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
    ProblemView body = response.getBody();
    assertThat(body).isNotNull();
    assertThat(body.status()).isEqualTo(503);
    assertThat(body.code()).isEqualTo("STORAGE_UNAVAILABLE");
    assertThat(body.detail())
        .doesNotContain(
            "jdbc", "postgresql", "SELECT", "password", "m02_test", "secretdb", "10.0.0.5");
  }

  private static void checkForbiddenImports(
      Path layerDir, List<String> forbiddenPrefixes, List<String> violations) throws Exception {
    if (!Files.isDirectory(layerDir)) {
      return;
    }
    try (Stream<Path> files = Files.walk(layerDir)) {
      for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
        String source = Files.readString(file);
        Matcher matcher = IMPORT_LINE.matcher(source);
        while (matcher.find()) {
          String imported = matcher.group(1);
          for (String prefix : forbiddenPrefixes) {
            if (imported.startsWith(prefix)) {
              violations.add(file.getFileName() + " illegally imports " + imported);
            }
          }
        }
      }
    }
  }
}
