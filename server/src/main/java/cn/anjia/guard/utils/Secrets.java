package cn.anjia.guard.utils;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.HexFormat;

public final class Secrets {

  private static final SecureRandom R = new SecureRandom();

  public static String random() {
    return HexFormat.of().formatHex(R.generateSeed(32));
  }

  public static String md5(String s) {
    return digest("MD5", s);
  }

  public static String hash(String s) {
    return digest("SHA-256", s);
  }

  private static String digest(String algo, String s) {
    try {
      return HexFormat.of().formatHex(
        MessageDigest.getInstance(algo).digest(s.getBytes(StandardCharsets.UTF_8))
      );
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  public static boolean equal(String a, String b) {
    return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
  }
}
