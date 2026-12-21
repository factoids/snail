import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.stream.Collectors;

public class Token {

  public static void main(String[] args) throws Exception {
    String pem = Files.readString(Path.of(args[0]))
        .replaceAll("-----[A-Z ]+-----", "")
        .replaceAll("\\s", "");
    PrivateKey key =
        KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(pem)));
    List<String> roles = args.length > 1 ? Arrays.asList(args).subList(1, args.length) : List.of("letters:write");
    long now = Instant.now().getEpochSecond();
    String header = "{\"alg\":\"RS256\",\"typ\":\"JWT\"}";
    String payload = "{\"sub\":\"letters-dev-user\",\"iss\":\"letters-dev\",\"iat\":%d,\"exp\":%d,\"roles\":[%s]}"
        .formatted(
            now, now + 3600, roles.stream().map(role -> "\"" + role + "\"").collect(Collectors.joining(",")));
    String signingInput = base64(header.getBytes(StandardCharsets.UTF_8)) + "."
        + base64(payload.getBytes(StandardCharsets.UTF_8));
    Signature signature = Signature.getInstance("SHA256withRSA");
    signature.initSign(key);
    signature.update(signingInput.getBytes(StandardCharsets.US_ASCII));
    System.out.println(signingInput + "." + base64(signature.sign()));
  }

  private static String base64(byte[] bytes) {
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }
}
