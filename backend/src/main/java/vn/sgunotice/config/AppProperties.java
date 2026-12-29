package vn.sgunotice.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
    PublicConfigProps publicConfig,
    SourcesProps sources,
    FeedProps feed,
    ImportProps archiveImport) {
  public AppProperties {
    publicConfig = publicConfig != null ? publicConfig : PublicConfigProps.defaults();
    sources = sources != null ? sources : SourcesProps.defaults();
    feed = feed != null ? feed : FeedProps.defaults();
    archiveImport = archiveImport != null ? archiveImport : ImportProps.defaults();
  }

  public record PublicConfigProps(
      String facultyKey, String facultyName, boolean telegramEnabled, String telegramChannelUrl) {
    public static PublicConfigProps defaults() {
      return new PublicConfigProps("sgu-cntt", "Công nghệ thông tin", false, null);
    }

    public PublicConfigProps {
      facultyKey = (facultyKey == null || facultyKey.isBlank()) ? "sgu-cntt" : facultyKey.trim();
      facultyName =
          (facultyName == null || facultyName.isBlank())
              ? "Công nghệ thông tin"
              : facultyName.trim();
      if (telegramChannelUrl != null && telegramChannelUrl.isBlank()) {
        telegramChannelUrl = null;
      }
    }
  }

  public record SourcesProps(Duration staleAfter) {
    public static SourcesProps defaults() {
      return new SourcesProps(Duration.ofHours(2));
    }

    public SourcesProps {
      staleAfter =
          (staleAfter == null || staleAfter.isNegative() || staleAfter.isZero())
              ? Duration.ofHours(2)
              : staleAfter;
    }
  }

  public record FeedProps(String cursorHmacSecret) {
    public static FeedProps defaults() {
      return new FeedProps(null);
    }

    public FeedProps {
      if (cursorHmacSecret != null && cursorHmacSecret.isBlank()) {
        cursorHmacSecret = null;
      }
    }
  }

  public record ImportProps(
      boolean enabled, String archivePath, boolean dryRun, String allowedBaseDir) {
    public static ImportProps defaults() {
      return new ImportProps(false, null, true, null);
    }
  }
}
