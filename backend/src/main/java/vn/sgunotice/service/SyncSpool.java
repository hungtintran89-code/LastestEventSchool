package vn.sgunotice.service;

import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;
import vn.sgunotice.config.SyncProperties;
import vn.sgunotice.crawler.spi.SourcePage;
import vn.sgunotice.dto.SourceConfiguration;

/** A private durable volume, not a web-served folder. No credentials or executable source HTML. */
@Service
@Profile("!foundation")
public class SyncSpool {
  public record Batch(
      int version,
      UUID id,
      UUID sourceId,
      UUID cycleId,
      UUID runId,
      String identity,
      String beforeCursor,
      Instant receivedAt,
      SourcePage page) {}

  public record Pending(Path path, Batch batch) {}

  private static final long MAX_FILE = 8 * 1024 * 1024;
  private final SyncProperties props;
  private final JsonMapper mapper;

  public SyncSpool(SyncProperties props, JsonMapper mapper) {
    this.props = props;
    this.mapper = mapper;
  }

  public static String identity(SourceConfiguration s) {
    return s.kind() + "|" + s.url() + "|" + s.externalProviderId();
  }

  public synchronized Pending write(Batch batch) {
    Path root = root();
    byte[] data = mapper.writeValueAsBytes(batch);
    if (data.length > MAX_FILE) throw new OperationException(507, "SPOOL_BATCH_TOO_LARGE");
    try (var files = Files.list(root)) {
      long used = 0;
      int count = 0;
      for (Path p : files.toList()) {
        if (Files.isSymbolicLink(p) || !Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS))
          throw new OperationException(503, "SPOOL_UNSAFE_ENTRY");
        used += Files.size(p);
        count++;
      }
      if (used + data.length > props.maxSpoolBytes() || count >= 1000)
        throw new OperationException(507, "SPOOL_FULL");
    } catch (IOException e) {
      throw new OperationException(503, "SPOOL_IO_ERROR");
    }
    Path
        target =
            root.resolve(
                batch.sourceId()
                    + "_"
                    + batch.receivedAt().toEpochMilli()
                    + "-"
                    + batch.id()
                    + ".json"),
        temporary = root.resolve(batch.id() + ".tmp");
    try {
      try (var channel =
          FileChannel.open(
              temporary,
              StandardOpenOption.CREATE_NEW,
              StandardOpenOption.WRITE,
              LinkOption.NOFOLLOW_LINKS)) {
        ByteBuffer b = ByteBuffer.wrap(data);
        while (b.hasRemaining()) channel.write(b);
        channel.force(true);
      }
      // No non-atomic fallback: a filesystem without atomic rename is unsuitable for this spool.
      Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE);
      return new Pending(target, batch);
    } catch (IOException e) {
      throw new OperationException(503, "SPOOL_IO_ERROR");
    }
  }

  public synchronized List<Pending> pending(UUID source) {
    Path root = root();
    List<Pending> result = new ArrayList<>();
    try (var files = Files.list(root)) {
      var paths = files.sorted().limit(1001).toList();
      if (paths.size() > 1000) throw new OperationException(507, "SPOOL_FULL");
      for (Path p : paths) {
        if (Files.isSymbolicLink(p) || !Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS))
          throw new OperationException(503, "SPOOL_UNSAFE_ENTRY");
        if (p.getFileName().toString().endsWith(".tmp"))
          continue; // Incomplete write is never treated as a fetched batch.
        if (!p.getFileName().toString().matches("[0-9a-f-]{36}_[0-9]{1,16}-[0-9a-f-]{36}\\.json"))
          throw new OperationException(503, "SPOOL_UNSAFE_ENTRY");
        if (!p.getFileName().toString().startsWith(source + "_")) continue;
        try (var stream = Files.newInputStream(p, LinkOption.NOFOLLOW_LINKS)) {
          byte[] data = stream.readNBytes((int) MAX_FILE + 1);
          if (data.length > MAX_FILE) throw new OperationException(503, "SPOOL_BATCH_TOO_LARGE");
          Batch b = mapper.readValue(data, Batch.class);
          if (b == null
              || b.version() != 1
              || b.id() == null
              || b.sourceId() == null
              || b.cycleId() == null
              || b.runId() == null
              || b.page() == null
              || b.receivedAt() == null
              || b.identity() == null) throw new OperationException(503, "SPOOL_INVALID_BATCH");
          if (!b.sourceId().equals(source))
            throw new OperationException(503, "SPOOL_INVALID_BATCH");
          result.add(new Pending(p, b));
        }
      }
      return result;
    } catch (IOException | tools.jackson.core.JacksonException e) {
      throw new OperationException(503, "SPOOL_IO_ERROR");
    }
  }

  public synchronized void remove(Pending pending) {
    Path root = root();
    Path path = pending.path().toAbsolutePath().normalize();
    if (!path.getParent().equals(root) || Files.isSymbolicLink(path))
      throw new OperationException(503, "SPOOL_UNSAFE_ENTRY");
    try {
      Files.deleteIfExists(path);
    } catch (IOException e) {
      throw new OperationException(503, "SPOOL_IO_ERROR");
    }
  }

  private Path root() {
    if (props.spoolDir() == null || props.spoolDir().isBlank())
      throw new OperationException(503, "SPOOL_NOT_CONFIGURED");
    Path path = Path.of(props.spoolDir()).toAbsolutePath().normalize();
    for (Path p = path; p != null; p = p.getParent())
      if (Files.isSymbolicLink(p)) throw new OperationException(503, "SPOOL_UNSAFE_PATH");
    try {
      Files.createDirectories(path);
      if (!Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) throw new IOException();
      return path;
    } catch (IOException e) {
      throw new OperationException(503, "SPOOL_IO_ERROR");
    }
  }
}
