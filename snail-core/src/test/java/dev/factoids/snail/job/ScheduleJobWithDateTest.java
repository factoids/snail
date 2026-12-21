package dev.factoids.snail.job;

import static dev.factoids.snail.job.FakeClient.assertRejected;
import static org.assertj.core.api.Assertions.assertThat;

import dev.factoids.snail.db.FakeDatabase;
import io.helidon.microprofile.testing.AddConfigSource;
import io.helidon.microprofile.testing.junit5.HelidonTest;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response;
import java.time.Duration;
import java.time.Instant;
import org.eclipse.microprofile.config.spi.ConfigSource;
import org.junit.jupiter.api.Test;

@HelidonTest
class ScheduleJobWithDateTest {

  @Inject
  FakeClient client;

  @AddConfigSource
  static ConfigSource database() {
    return new FakeDatabase();
  }

  @Test
  void happyPath() {
    try (Response response = scheduleJobIn(Duration.ofDays(27))) {
      assertThat(response.getStatus()).isEqualTo(200);
    }
  }

  @Test
  void acceptJobWhenDateIsInThePast() {
    try (Response response = scheduleJobIn(Duration.ofDays(-27))) {
      assertThat(response.getStatus()).isEqualTo(200);
    }
  }

  @Test
  void rejectJobWhenDateIsMissing() {
    try (Response response = client.scheduleJob("{\"payload\":{\"recipient\":\"coco\"}}")) {
      assertRejected(response, 400, "scheduled_at must not be null");
    }
  }

  @Test
  void rejectJobWhenDateIsNotADate() {
    try (Response response = scheduleJobAt("\"tomorrow\"")) {
      assertRejected(response, 400, "Unable to process JSON");
    }
  }

  @Test
  void rejectJobWhenDateIsANumber() {
    try (Response response = scheduleJobAt("1797877436")) {
      assertRejected(response, 400, "Unable to process JSON");
    }
  }

  @Test
  void rejectJobWhenDateHasNoOffset() {
    try (Response response = scheduleJobAt("\"2026-12-22T09:00:00\"")) {
      assertRejected(response, 400, "Unable to process JSON");
    }
  }

  @Test
  void rejectJobWhenDateIsMoreThanOneMonthAhead() {
    try (Response response = scheduleJobIn(Duration.ofDays(32))) {
      assertRejected(response, 400, "scheduled_at must not be more than 1 month in the future");
    }
  }

  @Test
  void rejectJobWhenDateIsMoreThanOneMonthAgo() {
    try (Response response = scheduleJobIn(Duration.ofDays(-32))) {
      assertRejected(response, 400, "scheduled_at must not be more than 1 month in the past");
    }
  }

  private Response scheduleJobIn(Duration delay) {
    return client.scheduleJob(FakeClient.letterTo("coco", Instant.now().plus(delay)));
  }

  private Response scheduleJobAt(String scheduledAt) {
    return client.scheduleJob("{\"scheduled_at\":%s,\"payload\":{\"recipient\":\"coco\"}}".formatted(scheduledAt));
  }
}
