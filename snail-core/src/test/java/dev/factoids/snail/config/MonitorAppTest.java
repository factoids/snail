package dev.factoids.snail.config;

import static org.assertj.core.api.Assertions.assertThat;

import dev.factoids.snail.db.FakeDatabase;
import io.helidon.microprofile.testing.AddConfigSource;
import io.helidon.microprofile.testing.Socket;
import io.helidon.microprofile.testing.junit5.HelidonTest;
import jakarta.inject.Inject;
import jakarta.ws.rs.client.Entity;
import jakarta.ws.rs.client.WebTarget;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.config.spi.ConfigSource;
import org.junit.jupiter.api.Test;

@HelidonTest
class MonitorAppTest {

  @Inject
  WebTarget api;

  @Inject
  @Socket("admin")
  WebTarget admin;

  @AddConfigSource
  static ConfigSource database() {
    return new FakeDatabase();
  }

  @Test
  void happyPath() {
    assertThat(status(admin.path("/health/started"))).isEqualTo(200);
    assertThat(status(admin.path("/health/live"))).isEqualTo(200);
    assertThat(status(admin.path("/health/ready"))).isEqualTo(200);
    assertThat(status(admin.path("/metrics"))).isEqualTo(200);
  }

  @Test
  void hideHealthAndMetricsOnApiPort() {
    assertThat(status(api.path("/health/started"))).isEqualTo(404);
    assertThat(status(api.path("/metrics"))).isEqualTo(404);
  }

  @Test
  void hideApiOnAdminPort() {
    try (Response response = admin.path("/api/v1/jobs").request().post(Entity.json("{}"))) {
      assertThat(response.getStatus()).isEqualTo(404);
    }
  }

  private static int status(WebTarget target) {
    try (Response response = target.request().get()) {
      return response.getStatus();
    }
  }
}
