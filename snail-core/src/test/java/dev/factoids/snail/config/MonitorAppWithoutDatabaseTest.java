package dev.factoids.snail.config;

import static org.assertj.core.api.Assertions.assertThat;

import io.helidon.microprofile.testing.Socket;
import io.helidon.microprofile.testing.junit5.HelidonTest;
import jakarta.inject.Inject;
import jakarta.ws.rs.client.WebTarget;
import jakarta.ws.rs.core.Response;
import org.junit.jupiter.api.Test;

@HelidonTest
class MonitorAppWithoutDatabaseTest {

  @Inject
  @Socket("admin")
  WebTarget admin;

  @Test
  void reportNotReadyButLive() {
    assertThat(status(admin.path("/health/ready"))).isEqualTo(503);
    assertThat(status(admin.path("/health/live"))).isEqualTo(200);
  }

  private static int status(WebTarget target) {
    try (Response response = target.request().get()) {
      return response.getStatus();
    }
  }
}
