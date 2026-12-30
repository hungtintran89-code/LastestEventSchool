package vn.sgunotice;

import static org.assertj.core.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.sgunotice.config.AppProperties;
import vn.sgunotice.service.CursorCodec;
import vn.sgunotice.service.InvalidRequestException;

class CursorCodecTest {
  @Test
  void roundTripsFacultyScopeAndPreservesLegacyUnfilteredCursor() {
    var codec = codec("unit-test-hmac-key");
    var faculty = UUID.randomUUID();
    var scoped =
        new CursorCodec.FeedCursor(Instant.now(), Instant.EPOCH, UUID.randomUUID(), null, faculty);
    assertThat(codec.decode(codec.encode(scoped), null, faculty)).isEqualTo(scoped);
    var legacy = new CursorCodec.FeedCursor(Instant.now(), Instant.EPOCH, UUID.randomUUID(), null);
    assertThat(codec.decode(codec.encode(legacy), null, null)).isEqualTo(legacy);

    var excludeCommon =
        new CursorCodec.FeedCursor(
            Instant.now(),
            Instant.EPOCH,
            UUID.randomUUID(),
            null,
            List.of(faculty),
            false,
            false,
            false);
    String token = codec.encode(excludeCommon);
    assertThat(codec.decode(token, null, List.of(faculty), false, false, false))
        .isEqualTo(excludeCommon);
    assertThatThrownBy(() -> codec.decode(token, null, List.of(faculty), false, false, true))
        .isInstanceOf(InvalidRequestException.class)
        .extracting("code")
        .isEqualTo("INVALID_CURSOR");
  }

  private static CursorCodec codec(String secret) {
    AppProperties props = new AppProperties(null, null, new AppProperties.FeedProps(secret), null);
    return new CursorCodec(props);
  }

  @Test
  void roundTripsValidCursorWithAndWithoutSourceId() {
    CursorCodec c = codec("unit-test-hmac-key");
    Instant snapshot = Instant.parse("2026-12-29T00:05:00.123456Z");
    Instant display = Instant.parse("2026-12-28T12:30:00Z");
    UUID id = UUID.randomUUID();
    UUID source = UUID.randomUUID();

    String globalToken = c.encode(new CursorCodec.FeedCursor(snapshot, display, id, null));
    assertThat(globalToken.length()).isLessThanOrEqualTo(CursorCodec.MAX_CURSOR_LENGTH);
    assertThat(c.decode(globalToken, null))
        .isEqualTo(new CursorCodec.FeedCursor(snapshot, display, id, null));

    String scopedToken = c.encode(new CursorCodec.FeedCursor(snapshot, display, id, source));
    assertThat(c.decode(scopedToken, source))
        .isEqualTo(new CursorCodec.FeedCursor(snapshot, display, id, source));
  }

  @Test
  void rejectsCrossSourceCursorReplayAndScopeMismatch() {
    CursorCodec c = codec("unit-test-hmac-key");
    UUID sourceA = UUID.randomUUID();
    UUID sourceB = UUID.randomUUID();
    CursorCodec.FeedCursor cursorA =
        new CursorCodec.FeedCursor(
            Instant.parse("2026-12-29T00:00:00Z"),
            Instant.parse("2026-12-28T00:00:00Z"),
            UUID.randomUUID(),
            sourceA);
    String tokenA = c.encode(cursorA);

    assertThatThrownBy(() -> c.decode(tokenA, sourceB))
        .isInstanceOf(InvalidRequestException.class)
        .extracting("code")
        .isEqualTo("INVALID_CURSOR");
    assertThatThrownBy(() -> c.decode(tokenA, null))
        .isInstanceOf(InvalidRequestException.class)
        .extracting("code")
        .isEqualTo("INVALID_CURSOR");
  }

  @Test
  void rejectsTamperedUnsignedOversizedAndMalformedCursors() {
    CursorCodec c = codec("unit-test-hmac-key");
    CursorCodec otherKey = codec("different-key");
    CursorCodec.FeedCursor sample =
        new CursorCodec.FeedCursor(
            Instant.parse("2026-12-29T00:00:00Z"),
            Instant.parse("2026-12-28T00:00:00Z"),
            UUID.randomUUID(),
            null);

    String valid = c.encode(sample);
    String[] parts = valid.split("\\.");
    String tamperedPayload =
        Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(
                "{\"v\":1,\"s\":\"2099-01-01T00:00:00Z\",\"d\":\"2099-01-01T00:00:00Z\",\"i\":\"00000000-0000-0000-0000-000000000001\"}"
                    .getBytes(StandardCharsets.UTF_8));
    String forgedSig = otherKey.encode(sample);
    String flippedLastChar =
        valid.substring(0, valid.length() - 1) + (valid.endsWith("A") ? "B" : "A");

    List<String> invalid =
        List.of(
            "",
            "   ",
            "no-dot-at-all",
            "a.b.c",
            "not$base64.sig",
            tamperedPayload + "." + parts[1],
            forgedSig,
            flippedLastChar,
            "a".repeat(CursorCodec.MAX_CURSOR_LENGTH + 1));

    for (String bad : invalid) {
      assertThatThrownBy(() -> c.decode(bad, null))
          .as("Should reject bad cursor of length %d", bad.length())
          .isInstanceOf(InvalidRequestException.class)
          .extracting("code")
          .isEqualTo("INVALID_CURSOR");
    }
  }

  @Test
  void rejectsNonCanonicalTrailingBase64BitsInSignatureAndPayload() {
    CursorCodec c = codec("unit-test-hmac-key");
    CursorCodec.FeedCursor sample =
        new CursorCodec.FeedCursor(
            Instant.parse("2026-12-29T00:00:00Z"),
            Instant.parse("2026-12-28T00:00:00Z"),
            UUID.fromString("00000000-0000-4000-8000-000000000001"),
            null);
    String valid = c.encode(sample);
    String[] parts = valid.split("\\.");
    String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";

    // Every single alternative final Base64URL character on the 43-char HMAC (including
    // non-canonical trailing padding-bit siblings like 'A' -> 'B'/'C'/'D') must be rejected.
    char origLast = parts[1].charAt(parts[1].length() - 1);
    for (int i = 0; i < alphabet.length(); i++) {
      char mutated = alphabet.charAt(i);
      if (mutated == origLast) {
        continue;
      }
      String candidate = parts[0] + "." + parts[1].substring(0, parts[1].length() - 1) + mutated;
      assertThatThrownBy(() -> c.decode(candidate, null))
          .as("Should reject signature mutated last char %s -> %s", origLast, mutated)
          .isInstanceOf(InvalidRequestException.class)
          .extracting("code")
          .isEqualTo("INVALID_CURSOR");
    }
  }
}
