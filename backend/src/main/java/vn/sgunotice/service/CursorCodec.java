package vn.sgunotice.service;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;
import vn.sgunotice.config.AppProperties;

/**
 * Opaque, HMAC-authenticated v1 keyset cursor scoped to snapshotAt, sourceId, commonOnly, and
 * sorted facultyIds.
 *
 * <p>Format: {@code base64url(jsonPayload) + "." + base64url(hmacSha256)}.
 */
@Component
public class CursorCodec {
  public static final int MAX_CURSOR_LENGTH = 2048;
  private static final int MAX_PAYLOAD_BYTES = 1024;
  private static final int MAX_FACULTY_IDS = 20;
  private static final int HMAC_BYTES = 32;
  private static final int VERSION = 1;
  private static final Pattern BASE64URL_TOKEN = Pattern.compile("^[A-Za-z0-9_-]+$");
  private static final Pattern STRICT_UUID =
      Pattern.compile(
          "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");
  private static final URI INVALID_CURSOR_TYPE =
      URI.create("https://sgunotice.invalid/problems/invalid-cursor");

  private final JsonMapper strictMapper;
  private final byte[] hmacKey;

  public CursorCodec(AppProperties properties) {
    this.strictMapper =
        JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();
    this.hmacKey = deriveKey(properties.feed().cursorHmacSecret());
  }

  public record FeedCursor(
      Instant snapshotAt,
      Instant displayTime,
      UUID id,
      UUID sourceId,
      List<UUID> facultyIds,
      boolean commonOnly,
      boolean drlOnly,
      boolean includeCommon) {
    public FeedCursor(
        Instant snapshotAt,
        Instant displayTime,
        UUID id,
        UUID sourceId,
        List<UUID> facultyIds,
        boolean commonOnly,
        boolean drlOnly) {
      this(snapshotAt, displayTime, id, sourceId, facultyIds, commonOnly, drlOnly, true);
    }

    public FeedCursor(
        Instant snapshotAt,
        Instant displayTime,
        UUID id,
        UUID sourceId,
        List<UUID> facultyIds,
        boolean commonOnly) {
      this(snapshotAt, displayTime, id, sourceId, facultyIds, commonOnly, false, true);
    }

    public FeedCursor(Instant snapshotAt, Instant displayTime, UUID id, UUID sourceId) {
      this(snapshotAt, displayTime, id, sourceId, List.of(), false, false, true);
    }

    public FeedCursor(
        Instant snapshotAt, Instant displayTime, UUID id, UUID sourceId, UUID facultyId) {
      this(
          snapshotAt,
          displayTime,
          id,
          sourceId,
          facultyId == null ? List.of() : List.of(facultyId),
          false,
          false,
          true);
    }

    public FeedCursor {
      Objects.requireNonNull(snapshotAt);
      Objects.requireNonNull(displayTime);
      Objects.requireNonNull(id);
      facultyIds = normalizeFaculties(facultyIds);
      if (commonOnly && !facultyIds.isEmpty()) {
        throw new IllegalArgumentException("commonOnly cannot be combined with facultyIds");
      }
      if (!includeCommon && (commonOnly || facultyIds.isEmpty())) {
        throw new IllegalArgumentException(
            "includeCommon=false requires facultyIds without commonOnly");
      }
    }

    public UUID facultyId() {
      return facultyIds.size() == 1 ? facultyIds.getFirst() : null;
    }
  }

  public String encode(FeedCursor cursor) {
    Objects.requireNonNull(cursor);
    List<UUID> facs = cursor.facultyIds();
    String singleFaculty = facs.size() == 1 ? facs.getFirst().toString() : null;
    List<String> multiFaculties =
        facs.size() > 1 ? facs.stream().map(UUID::toString).toList() : null;
    CursorPayload payload =
        new CursorPayload(
            VERSION,
            cursor.snapshotAt().toString(),
            cursor.displayTime().toString(),
            cursor.id().toString(),
            cursor.sourceId() == null ? null : cursor.sourceId().toString(),
            singleFaculty,
            multiFaculties,
            cursor.commonOnly() ? Boolean.TRUE : null,
            cursor.drlOnly() ? Boolean.TRUE : null,
            cursor.includeCommon() ? null : Boolean.FALSE);
    byte[] jsonBytes = strictMapper.writeValueAsBytes(payload);
    if (jsonBytes.length > MAX_PAYLOAD_BYTES) {
      throw new IllegalStateException("Encoded cursor payload exceeds limit");
    }
    byte[] signature = computeHmac(jsonBytes);
    Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
    String token = encoder.encodeToString(jsonBytes) + "." + encoder.encodeToString(signature);
    if (token.length() > MAX_CURSOR_LENGTH) {
      throw new IllegalStateException("Encoded cursor exceeds max length");
    }
    return token;
  }

  public FeedCursor decode(String rawCursor, UUID expectedSourceId) {
    return decode(rawCursor, expectedSourceId, List.of(), false);
  }

  public FeedCursor decode(String rawCursor, UUID expectedSourceId, UUID expectedFacultyId) {
    return decode(
        rawCursor,
        expectedSourceId,
        expectedFacultyId == null ? List.of() : List.of(expectedFacultyId),
        false);
  }

  public FeedCursor decode(
      String rawCursor,
      UUID expectedSourceId,
      List<UUID> expectedFacultyIds,
      boolean expectedCommonOnly) {
    return decode(rawCursor, expectedSourceId, expectedFacultyIds, expectedCommonOnly, false);
  }

  public FeedCursor decode(
      String rawCursor,
      UUID expectedSourceId,
      List<UUID> expectedFacultyIds,
      boolean expectedCommonOnly,
      boolean expectedDrlOnly) {
    return decode(
        rawCursor, expectedSourceId, expectedFacultyIds, expectedCommonOnly, expectedDrlOnly, true);
  }

  public FeedCursor decode(
      String rawCursor,
      UUID expectedSourceId,
      List<UUID> expectedFacultyIds,
      boolean expectedCommonOnly,
      boolean expectedDrlOnly,
      boolean expectedIncludeCommon) {
    if (rawCursor == null || rawCursor.isBlank() || rawCursor.length() > MAX_CURSOR_LENGTH) {
      throw invalidCursor("Cursor is missing, empty, or exceeds maximum length.");
    }
    int dot = rawCursor.indexOf('.');
    if (dot <= 0 || dot >= rawCursor.length() - 1 || rawCursor.indexOf('.', dot + 1) >= 0) {
      throw invalidCursor("Cursor format is invalid.");
    }
    String payloadPart = rawCursor.substring(0, dot);
    String sigPart = rawCursor.substring(dot + 1);
    if (!BASE64URL_TOKEN.matcher(payloadPart).matches()
        || !BASE64URL_TOKEN.matcher(sigPart).matches()) {
      throw invalidCursor("Cursor encoding is invalid.");
    }

    byte[] payloadBytes;
    byte[] providedSig;
    try {
      Base64.Decoder decoder = Base64.getUrlDecoder();
      payloadBytes = decoder.decode(payloadPart);
      providedSig = decoder.decode(sigPart);
    } catch (IllegalArgumentException ex) {
      throw invalidCursor("Cursor Base64URL payload could not be decoded.");
    }

    if (payloadBytes.length == 0
        || payloadBytes.length > MAX_PAYLOAD_BYTES
        || providedSig.length != HMAC_BYTES) {
      throw invalidCursor("Cursor payload or signature size is invalid.");
    }

    Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
    if (!encoder.encodeToString(payloadBytes).equals(payloadPart)) {
      throw invalidCursor("Cursor payload encoding is not canonical Base64URL.");
    }

    byte[] expectedSig = computeHmac(payloadBytes);
    String expectedSigPart = encoder.encodeToString(expectedSig);
    if (!MessageDigest.isEqual(expectedSig, providedSig)
        || !MessageDigest.isEqual(
            expectedSigPart.getBytes(StandardCharsets.UTF_8),
            sigPart.getBytes(StandardCharsets.UTF_8))) {
      throw invalidCursor("Cursor signature verification failed.");
    }

    CursorPayload parsed;
    try {
      parsed = strictMapper.readValue(payloadBytes, CursorPayload.class);
    } catch (JacksonException ex) {
      throw invalidCursor("Cursor structure is invalid.");
    }

    if (parsed == null || parsed.v() == null || parsed.v() != VERSION) {
      throw invalidCursor("Unsupported cursor version.");
    }

    Instant snapshotAt = parseStrictInstant(parsed.s());
    Instant displayTime = parseStrictInstant(parsed.d());
    UUID id = parseStrictUuid(parsed.i());
    UUID sourceId = parsed.f() == null ? null : parseStrictUuid(parsed.f());
    boolean commonOnly = Boolean.TRUE.equals(parsed.co());

    if (parsed.c() != null && parsed.cs() != null) {
      throw invalidCursor("Cursor faculty scope is ambiguous.");
    }
    List<UUID> facultyIds;
    if (parsed.c() != null) {
      facultyIds = List.of(parseStrictUuid(parsed.c()));
    } else if (parsed.cs() != null) {
      if (parsed.cs().isEmpty() || parsed.cs().size() > MAX_FACULTY_IDS) {
        throw invalidCursor("Cursor faculty list size is invalid.");
      }
      List<UUID> decoded = new ArrayList<>(parsed.cs().size());
      for (String rawId : parsed.cs()) {
        decoded.add(parseStrictUuid(rawId));
      }
      facultyIds = normalizeFaculties(decoded);
    } else {
      facultyIds = List.of();
    }

    if (commonOnly && !facultyIds.isEmpty()) {
      throw invalidCursor("Cursor commonOnly conflicts with facultyIds.");
    }

    List<UUID> expectedNormalized = normalizeFaculties(expectedFacultyIds);
    if (!Objects.equals(sourceId, expectedSourceId)) {
      throw invalidCursor("Cursor does not match the requested sourceId filter.");
    }
    if (commonOnly != expectedCommonOnly || !Objects.equals(facultyIds, expectedNormalized)) {
      throw invalidCursor("Cursor does not match the requested faculty filter.");
    }
    boolean drlOnly = Boolean.TRUE.equals(parsed.dr());
    if (drlOnly != expectedDrlOnly)
      throw invalidCursor("Cursor does not match requested DRL filter.");
    boolean includeCommon = !Boolean.FALSE.equals(parsed.ic());
    if (!includeCommon && (commonOnly || facultyIds.isEmpty())) {
      throw invalidCursor("Cursor includeCommon scope is invalid.");
    }
    if (includeCommon != expectedIncludeCommon) {
      throw invalidCursor("Cursor does not match requested includeCommon filter.");
    }
    return new FeedCursor(
        snapshotAt, displayTime, id, sourceId, facultyIds, commonOnly, drlOnly, includeCommon);
  }

  private static List<UUID> normalizeFaculties(List<UUID> input) {
    if (input == null || input.isEmpty()) {
      return List.of();
    }
    return input.stream().filter(Objects::nonNull).distinct().sorted().toList();
  }

  private static Instant parseStrictInstant(String value) {
    if (value == null || value.isBlank()) {
      throw invalidCursor("Cursor timestamp is missing.");
    }
    try {
      return Instant.parse(value);
    } catch (DateTimeParseException ex) {
      throw invalidCursor("Cursor timestamp is invalid.");
    }
  }

  private static UUID parseStrictUuid(String value) {
    if (value == null || !STRICT_UUID.matcher(value).matches()) {
      throw invalidCursor("Cursor identifier is invalid.");
    }
    return UUID.fromString(value);
  }

  private byte[] computeHmac(byte[] data) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(hmacKey, "HmacSHA256"));
      return mac.doFinal(data);
    } catch (GeneralSecurityException ex) {
      throw new IllegalStateException("HmacSHA256 unavailable", ex);
    }
  }

  private static byte[] deriveKey(String configuredSecret) {
    if (configuredSecret != null && !configuredSecret.isBlank()) {
      try {
        return MessageDigest.getInstance("SHA-256")
            .digest(configuredSecret.getBytes(StandardCharsets.UTF_8));
      } catch (GeneralSecurityException ex) {
        throw new IllegalStateException("SHA-256 unavailable", ex);
      }
    }
    byte[] ephemeral = new byte[32];
    new SecureRandom().nextBytes(ephemeral);
    return ephemeral;
  }

  private static InvalidRequestException invalidCursor(String detail) {
    return new InvalidRequestException(
        "INVALID_CURSOR", INVALID_CURSOR_TYPE, "Invalid cursor", detail);
  }

  @JsonInclude(JsonInclude.Include.NON_NULL)
  private record CursorPayload(
      Integer v,
      String s,
      String d,
      String i,
      String f,
      String c,
      List<String> cs,
      Boolean co,
      Boolean dr,
      Boolean ic) {}
}
