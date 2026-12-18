package com.paylink.biller.integration.http;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Small signing helper shared by signed provider adapters and mock callback generation. */
public final class SignatureUtil {

  private SignatureUtil() {}

  public static String hmacSha256Hex(String secret, byte[] payload) {
    if (secret == null || secret.isBlank()) {
      throw new IllegalArgumentException("Signing secret must not be blank");
    }
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      return HexFormat.of().formatHex(mac.doFinal(payload));
    } catch (Exception ex) {
      throw new IllegalStateException("Unable to calculate HMAC-SHA256", ex);
    }
  }

  public static String sha256Hex(byte[] payload) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(payload));
    } catch (Exception ex) {
      throw new IllegalStateException("Unable to calculate SHA-256", ex);
    }
  }

  public static boolean constantTimeEquals(String expected, String actual) {
    if (expected == null || actual == null) {
      return false;
    }
    return MessageDigest.isEqual(
        expected.getBytes(StandardCharsets.UTF_8), actual.getBytes(StandardCharsets.UTF_8));
  }
}
