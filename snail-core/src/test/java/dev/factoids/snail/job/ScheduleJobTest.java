package dev.factoids.snail.job;

import static dev.factoids.snail.job.FakeClient.assertRejected;
import static org.assertj.core.api.Assertions.assertThat;

import dev.factoids.snail.auth.FakeJwt;
import dev.factoids.snail.db.FakeDatabase;
import io.helidon.microprofile.testing.AddConfigSource;
import io.helidon.microprofile.testing.junit5.HelidonTest;
import jakarta.inject.Inject;
import jakarta.ws.rs.client.WebTarget;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.io.IOException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.eclipse.microprofile.config.spi.ConfigSource;
import org.jdbi.v3.core.Jdbi;
import org.junit.jupiter.api.Test;

@HelidonTest
class ScheduleJobTest {

  @Inject
  FakeClient client;

  @Inject
  WebTarget target;

  @Inject
  Jdbi jdbi;

  @AddConfigSource
  static ConfigSource database() {
    return new FakeDatabase();
  }

  @Test
  void happyPath() {
    String key = "01jg3zk7v9m2qx4t8w6r5n0cbd";
    Instant scheduledAt = Instant.now().truncatedTo(ChronoUnit.SECONDS);

    try (Response response = client.scheduleJob(key, FakeClient.letterTo("coco", scheduledAt))) {
      Map<String, Object> job = onlyWaitingJob(scheduledAt);
      assertThat(response.getStatus()).isEqualTo(200);
      assertThat(response.readEntity(String.class))
          .isEqualTo("{\"job_id\":%d}".formatted((Long) job.get("job_id")));
      assertThat(job)
          .containsEntry("idempotency_key", key)
          .containsEntry("payload", "{\"recipient\":\"coco\"}")
          .containsEntry("attempt", 1)
          .containsEntry("on_time", true);
    }
  }

  @Test
  void rejectJobWhenPayloadIsMissing() {
    try (Response response = client.scheduleJob("{}")) {
      assertRejected(response, 400, "payload must not be empty");
    }
  }

  @Test
  void rejectJobWhenPayloadIsNull() {
    try (Response response = client.scheduleJob("{\"payload\":null}")) {
      assertRejected(response, 400, "payload must not be empty");
    }
  }

  @Test
  void rejectJobWhenRequestIsTooLarge() throws IOException {
    assertThat(statusLine("Content-Length: 1048577\r\n\r\n")).isEqualTo("HTTP/1.1 413");
    assertThat(statusLine("Transfer-Encoding: chunked\r\n\r\n100001\r\n")).isEqualTo("HTTP/1.1 413");
  }

  @Test
  void rejectJobWhenTokenIsMissing() {
    try (Response response = client.scheduleJob(FakeClient.newKey(), "{", null)) {
      assertThat(response.getStatus()).isEqualTo(401);
      assertThat(response.getMediaType().isCompatible(MediaType.TEXT_PLAIN_TYPE))
          .isTrue();
    }
  }

  @Test
  void rejectJobWhenUserHasNoRole() {
    String json = FakeClient.letterTo("coco", Instant.now());

    try (Response response =
        client.scheduleJob(FakeClient.newKey(), json, FakeJwt.bearer(Map.of("roles", List.of())))) {
      assertRejected(response, 403, "missing role jobs");
    }
  }

  private Map<String, Object> onlyWaitingJob(Instant scheduledAt) {
    return jdbi.withHandle(handle -> handle.createQuery("""
select job_id, idempotency_key, payload::text as payload, attempt, scheduled_at = :scheduledAt as on_time
from jobs join job_payloads using (job_id)
""")
        .bind("scheduledAt", scheduledAt)
        .mapToMap()
        .one());
  }

  private String statusLine(String lengthAndBody) throws IOException {
    String request = """
POST /api/v1/jobs HTTP/1.1\r
Host: localhost\r
Authorization: %s\r
Content-Type: application/json\r
Idempotency-Key: %s\r
""".formatted(FakeJwt.bearer(), FakeClient.newKey()) + lengthAndBody;
    try (Socket socket =
        new Socket(target.getUri().getHost(), target.getUri().getPort())) {
      socket.setSoTimeout(5000);
      socket.getOutputStream().write(request.getBytes(StandardCharsets.US_ASCII));
      return new String(socket.getInputStream().readNBytes(12), StandardCharsets.US_ASCII);
    }
  }
}
