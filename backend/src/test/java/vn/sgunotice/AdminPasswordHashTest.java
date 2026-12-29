package vn.sgunotice;

import static org.assertj.core.api.Assertions.*;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import vn.sgunotice.cli.AdminPasswordHash;

class AdminPasswordHashTest {
  @Test
  void standardEncoderRoundTripPreservesSpacesAndRejectsOutOfBounds() throws Exception {
    String password = " Test-only-admin-password ";
    String hash =
        AdminPasswordHash.hash(new ByteArrayInputStream(password.getBytes(StandardCharsets.UTF_8)));
    assertThat(PasswordEncoderFactories.createDelegatingPasswordEncoder().matches(password, hash))
        .isTrue();
    assertThatThrownBy(() ->
            AdminPasswordHash.hash(
                new ByteArrayInputStream("short".getBytes(StandardCharsets.UTF_8))))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() ->
            AdminPasswordHash.hash(
                new ByteArrayInputStream("x".repeat(73).getBytes(StandardCharsets.UTF_8))))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
