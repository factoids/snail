package dev.factoids.snail.auth;

import static org.assertj.core.api.Assertions.assertThat;

import io.helidon.microprofile.testing.AddBean;
import io.helidon.microprofile.testing.junit5.HelidonTest;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.client.WebTarget;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.security.GeneralSecurityException;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

@HelidonTest
@AddBean(AuthenticateUserTest.WhoAmIResource.class)
class AuthenticateUserTest {

  @Inject
  WebTarget target;

  @Test
  void happyPath() {
    try (Response response = whoami(FakeJwt.bearer())) {
      assertThat(response.getStatus()).isEqualTo(200);
      assertThat(response.readEntity(String.class)).isEqualTo("test-user [jobs]");
    }
  }

  @Test
  void rejectRequestWhenTokenIsMissing() {
    assertRejected(null);
  }

  @Test
  void rejectRequestWhenTokenIsSignedWithAnotherKey() throws GeneralSecurityException {
    KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
    generator.initialize(2048);

    assertRejected(
        "Bearer " + FakeJwt.token(Map.of(), generator.generateKeyPair().getPrivate()));
  }

  @Test
  void rejectRequestWhenTokenIsFromAnotherIssuer() {
    assertRejected(FakeJwt.bearer(Map.of("iss", "someone-else")));
  }

  @Test
  void rejectRequestWhenTokenHasExpired() {
    long anHourAgo = Instant.now().minusSeconds(3600).getEpochSecond();

    assertRejected(FakeJwt.bearer(Map.of("iat", anHourAgo - 60, "exp", anHourAgo)));
  }

  private Response whoami(@Nullable String authorization) {
    return target.path("/whoami")
        .request()
        .header(HttpHeaders.AUTHORIZATION, authorization)
        .get();
  }

  private void assertRejected(@Nullable String authorization) {
    try (Response response = whoami(authorization)) {
      assertThat(response.getStatus()).isEqualTo(401);
      assertThat(response.getMediaType().isCompatible(MediaType.TEXT_PLAIN_TYPE))
          .isTrue();
    }
  }

  @Path("/whoami")
  public static class WhoAmIResource {

    @GET
    @Produces(MediaType.TEXT_PLAIN)
    public String whoami(@Context User user) {
      return user.id() + " " + user.roles();
    }
  }
}
