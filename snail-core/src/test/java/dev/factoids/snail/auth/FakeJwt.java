package dev.factoids.snail.auth;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class FakeJwt {

  public static final String ISSUER = "snail-test";

  private static final ObjectMapper MAPPER = new ObjectMapper();
  private static final PrivateKey KEY = readPrivateKey();

  private FakeJwt() {}

  public static String bearer() {
    return bearer(Map.of());
  }

  public static String bearer(Map<String, ?> claims) {
    return "Bearer " + token(claims, KEY);
  }

  public static String token(Map<String, ?> claims, PrivateKey key) {
    long now = Instant.now().getEpochSecond();
    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("sub", "test-user");
    payload.put("iss", ISSUER);
    payload.put("iat", now);
    payload.put("exp", now + 300);
    payload.put("roles", List.of("jobs"));
    payload.putAll(claims);
    String signingInput = encode(Map.of("alg", "RS256", "typ", "JWT")) + "." + encode(payload);
    return signingInput + "." + base64(sign(signingInput, key));
  }

  private static String encode(Map<String, ?> json) {
    try {
      return base64(MAPPER.writeValueAsBytes(json));
    } catch (JsonProcessingException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static byte[] sign(String signingInput, PrivateKey key) {
    try {
      Signature signature = Signature.getInstance("SHA256withRSA");
      signature.initSign(key);
      signature.update(signingInput.getBytes(StandardCharsets.US_ASCII));
      return signature.sign();
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }

  private static String base64(byte[] bytes) {
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  private static PrivateKey readPrivateKey() {
    try (InputStream in = Objects.requireNonNull(FakeJwt.class.getResourceAsStream("/jwt/private.pem"))) {
      String pem = new String(in.readAllBytes(), StandardCharsets.US_ASCII)
          .replaceAll("-----[A-Z ]+-----", "")
          .replaceAll("\\s", "");
      return KeyFactory.getInstance("RSA")
          .generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(pem)));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }
}
