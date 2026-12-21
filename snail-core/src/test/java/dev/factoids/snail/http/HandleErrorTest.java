package dev.factoids.snail.http;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import dev.factoids.snail.auth.FakeJwt;
import io.helidon.microprofile.testing.AddBean;
import io.helidon.microprofile.testing.junit5.HelidonTest;
import jakarta.inject.Inject;
import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.ServiceUnavailableException;
import jakarta.ws.rs.client.Entity;
import jakarta.ws.rs.client.Invocation;
import jakarta.ws.rs.client.WebTarget;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.junit.jupiter.api.Test;

@HelidonTest
@AddBean(HandleErrorTest.FailingResource.class)
class HandleErrorTest {

  @Inject
  WebTarget target;

  @Test
  void returnMessageOfClientError() {
    try (Response response = request("/failing/conflict").get()) {
      assertText(response, 409, "already taken");
    }
  }

  @Test
  void keepHeadersOfClientError() {
    try (Response response = request("/failing/conflict").delete()) {
      assertText(response, 405, "HTTP 405 Method Not Allowed");
      assertThat(response.getAllowedMethods()).contains("GET");
    }
  }

  @Test
  void rejectMalformedJson() {
    try (Response response = request("/failing/echo").post(Entity.json("{"))) {
      assertText(response, 400, "Unable to process JSON");
    }
  }

  @Test
  void hideDetailsOfUnexpectedError() {
    try (Response response = request("/failing/bug").get()) {
      assertText(response, 500, "Internal Server Error");
    }
  }

  @Test
  void hideMessageOfServerErrorButKeepHeaders() {
    try (Response response = request("/failing/busy").get()) {
      assertText(response, 503, "Service Unavailable");
      assertThat(response.getHeaderString("Retry-After")).isEqualTo("120");
    }
  }

  @Test
  void returnMessageWhenNotFound() {
    try (Response response = request("/failing/letter").get()) {
      assertText(response, 404, "letter 42 not found");
    }
  }

  private Invocation.Builder request(String path) {
    return target.path(path).request().header(HttpHeaders.AUTHORIZATION, FakeJwt.bearer());
  }

  private static void assertText(Response response, int status, String message) {
    assertThat(response.getStatus()).isEqualTo(status);
    assertThat(response.getMediaType().isCompatible(MediaType.TEXT_PLAIN_TYPE))
        .isTrue();
    assertThat(response.readEntity(String.class)).isEqualTo(message);
  }

  @Path("/failing")
  public static class FailingResource {
    @GET
    @Path("/conflict")
    public void conflict() {
      throw new ClientErrorException("already taken", Response.Status.CONFLICT);
    }

    @GET
    @Path("/letter")
    public void letter() {
      throw new NotFoundException("letter 42 not found");
    }

    @GET
    @Path("/busy")
    public void busy() {
      throw new ServiceUnavailableException("database is down", 120L);
    }

    @GET
    @Path("/bug")
    public void bug() {
      throw new IllegalStateException("secret detail");
    }

    @POST
    @Path("/echo")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public JsonNode echo(JsonNode body) {
      return body;
    }
  }
}
