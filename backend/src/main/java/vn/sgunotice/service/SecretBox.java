package vn.sgunotice.service;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Pure-Java AES-256-GCM envelope for encrypting admin-managed integration secrets at rest in
 * PostgreSQL (D-30). Ciphertext format: "v1:" + Base64(12-byte IV || ciphertext || 16-byte tag).
 */
public final class SecretBox {
  private static final String PREFIX = "v1:";
  private static final int IV_BYTES = 12;
  private static final int TAG_BITS = 128;

  private final SecretKeySpec keySpec;
  private final SecureRandom random = new SecureRandom();

  public SecretBox(byte[] masterSecret) {
    if (masterSecret == null || masterSecret.length == 0) {
      throw new IllegalArgumentException("Master secret must not be empty");
    }
    this.keySpec = new SecretKeySpec(deriveKey(masterSecret), "AES");
  }

  public String encrypt(String plaintext) {
    if (plaintext == null || plaintext.isEmpty()) {
      return null;
    }
    try {
      byte[] iv = new byte[IV_BYTES];
      random.nextBytes(iv);
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(Cipher.ENCRYPT_MODE, keySpec, new GCMParameterSpec(TAG_BITS, iv));
      byte[] ct = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
      ByteBuffer buf = ByteBuffer.allocate(iv.length + ct.length);
      buf.put(iv).put(ct);
      return PREFIX + Base64.getEncoder().encodeToString(buf.array());
    } catch (GeneralSecurityException ex) {
      throw new IllegalStateException("Secret encryption failed", ex);
    }
  }

  public String decrypt(String encoded) {
    if (encoded == null || encoded.isBlank()) {
      return null;
    }
    if (!encoded.startsWith(PREFIX)) {
      return null;
    }
    try {
      byte[] raw = Base64.getDecoder().decode(encoded.substring(PREFIX.length()));
      if (raw.length <= IV_BYTES + 16) {
        return null;
      }
      byte[] iv = new byte[IV_BYTES];
      System.arraycopy(raw, 0, iv, 0, IV_BYTES);
      byte[] ct = new byte[raw.length - IV_BYTES];
      System.arraycopy(raw, IV_BYTES, ct, 0, ct.length);
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(Cipher.DECRYPT_MODE, keySpec, new GCMParameterSpec(TAG_BITS, iv));
      return new String(cipher.doFinal(ct), StandardCharsets.UTF_8);
    } catch (GeneralSecurityException | IllegalArgumentException ex) {
      return null;
    }
  }

  private static byte[] deriveKey(byte[] masterSecret) {
    try {
      MessageDigest sha = MessageDigest.getInstance("SHA-256");
      sha.update("sgunotice:runtime-settings-v1:".getBytes(StandardCharsets.UTF_8));
      sha.update(masterSecret);
      return sha.digest();
    } catch (GeneralSecurityException ex) {
      throw new IllegalStateException(ex);
    }
  }
}
