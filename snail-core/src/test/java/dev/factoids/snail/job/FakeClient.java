package dev.factoids.snail.job;

import static org.assertj.core.api.Assertions.assertThat;

import dev.factoids.snail.auth.FakeJwt;
import jakarta.enterprise.context.Dependent;
import jakarta.inject.Inject;
import jakarta.ws.rs.client.Entity;
import jakarta.ws.rs.client.WebTarget;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

@Dependent
public class FakeClient {

  private static final AtomicInteger KEYS = new AtomicInteger();

  private final WebTarget jobs;

  @Inject
  public FakeClient(WebTarget target) {
    this.jobs = target.path("/api/v1/jobs");
  }

  static String newKey() {
    return "%026d".formatted(KEYS.incrementAndGet());
  }

  static String letterTo(String recipient, Instant scheduledAt) {
    return "{\"scheduled_at\":\"%s\",\"payload\":{\"recipient\":\"%s\"}}".formatted(scheduledAt, recipient);
  }

  Response scheduleJob(String json) {
    return scheduleJob(newKey(), json);
  }

  Response scheduleJob(@Nullable String idempotencyKey, String json) {
    return scheduleJob(idempotencyKey, json, FakeJwt.bearer());
  }

  Response scheduleJob(@Nullable String idempotencyKey, String json, @Nullable String authorization) {
    return jobs.request()
        .header(HttpHeaders.AUTHORIZATION, authorization)
        .header("Idempotency-Key", idempotencyKey)
        .post(Entity.json(json));
  }

  Response getJobStatus(long id) {
    return getJobStatus(id, FakeJwt.bearer());
  }

  Response getJobStatus(long id, String authorization) {
    return jobs.path(Long.toString(id))
        .request()
        .header(HttpHeaders.AUTHORIZATION, authorization)
        .get();
  }

  static Map<String, Double> metrics(WebTarget admin) {
    return admin.path("/metrics")
        .request()
        .get(String.class)
        .lines()
        .filter(line -> line.startsWith("snail_") && !line.contains("quantile"))
        .collect(Collectors.toMap(
            line -> line.replaceAll("\\{.*result=\"(\\w+)\".*", " $1")
                .replaceAll("\\{.*", ""),
            line -> Double.valueOf(line.substring(line.lastIndexOf(' ') + 1))));
  }

  static void assertRejected(Response response, int status, String message) {
    assertThat(response.getStatus()).isEqualTo(status);
    assertThat(response.getMediaType().isCompatible(MediaType.TEXT_PLAIN_TYPE))
        .isTrue();
    assertThat(response.readEntity(String.class)).isEqualTo(message);
  }
}
