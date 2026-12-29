package vn.sgunotice.cli;

import java.io.*;
import java.nio.charset.StandardCharsets;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;

/** Read from stdin only; never receive a password through process arguments or log it. */
public final class AdminPasswordHash {
  private AdminPasswordHash() {}

  public static void main(String[] args) throws IOException {
    System.out.print(hash(System.in));
  }

  public static String hash(InputStream in) throws IOException {
    byte[] buffer = in.readNBytes(73);
    if (buffer.length < 16 || buffer.length > 72)
      throw new IllegalArgumentException("Password length outside supported bounds");
    String password = new String(buffer, StandardCharsets.UTF_8);
    java.util.Arrays.fill(buffer, (byte) 0);
    if (password.length() < 16
        || password.getBytes(StandardCharsets.UTF_8).length > 72
        || password.chars().anyMatch(c -> c < 32))
      throw new IllegalArgumentException("Password length or characters not supported");
    return PasswordEncoderFactories.createDelegatingPasswordEncoder().encode(password);
  }
}
