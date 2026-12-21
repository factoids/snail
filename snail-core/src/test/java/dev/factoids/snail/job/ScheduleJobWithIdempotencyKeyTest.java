package dev.factoids.snail.job;

import static dev.factoids.snail.job.FakeClient.assertRejected;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.factoids.snail.db.FakeDatabase;
import dev.factoids.snail.util.IdempotencyKey;
import io.helidon.microprofile.testing.AddConfigSource;
import io.helidon.microprofile.testing.junit5.HelidonTest;
import jakarta.inject.Inject;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.core.Response;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.eclipse.microprofile.config.spi.ConfigSource;
import org.jdbi.v3.core.Jdbi;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@HelidonTest
class ScheduleJobWithIdempotencyKeyTest {

  private static final String KEY = "01jg3zk7v9m2qx4t8w6r5n0cbd";
  private static final String WRONG_LENGTH = "Idempotency-Key header must be 26 characters long";
  private static final String WRONG_CHARACTERS =
      "Idempotency-Key header must contain only lower case letters and digits";

  @Inject
  FakeClient client;

  @Inject
  JobDao jobDao;

  @Inject
  Jdbi jdbi;

  @AddConfigSource
  static ConfigSource database() {
    return new FakeDatabase();
  }

  @BeforeEach
  void emptyTables() {
    jdbi.useHandle(handle -> handle.execute("truncate job_payloads cascade"));
  }

  @Test
  void rejectJobWhenKeyIsAlreadyUsed() {
    Instant scheduledAt = Instant.now().truncatedTo(ChronoUnit.SECONDS);
    client.scheduleJob(KEY, FakeClient.letterTo("coco", scheduledAt)).close();

    try (Response response = client.scheduleJob(KEY, FakeClient.letterTo("bob", scheduledAt.plusSeconds(60)))) {
      assertAlreadyUsed(response);
    }

    assertThat(count("job_payloads where payload::text = '{\"recipient\":\"coco\"}'"))
        .isOne();
    assertThat(count("jobs where scheduled_at = '%s'".formatted(scheduledAt)))
        .isOne();
    assertThat(count("jobs")).isOne();
  }

  @Test
  void rejectJobWhenFirstJobHasAlreadyStarted() {
    client.scheduleJob(KEY, FakeClient.letterTo("coco", Instant.now())).close();
    jobDao.claim(1, Duration.ofMinutes(5));

    try (Response response = client.scheduleJob(KEY, FakeClient.letterTo("coco", Instant.now()))) {
      assertAlreadyUsed(response);
    }

    assertThat(count("jobs")).isZero();
  }

  @Test
  void rejectJobWhenKeyIsMissing() {
    assertRejectedKey(null, "Idempotency-Key header must not be empty");
  }

  @Test
  void rejectJobWhenKeyHasWrongLength() {
    assertRejectedKey("01jg3zk7v9m2qx4t8w6r5n0cb", WRONG_LENGTH);
    assertRejectedKey("01jg3zk7v9m2qx4t8w6r5n0cbde", WRONG_LENGTH);
  }

  @Test
  void rejectJobWhenKeyHasUpperCaseLetters() {
    assertRejectedKey("01JG3ZK7V9M2QX4T8W6R5N0CBD", WRONG_CHARACTERS);
    assertRejectedKey("01jg3zk7v9m2qx4t8w6r5n0cbD", WRONG_CHARACTERS);
  }

  @Test
  void rejectJobWhenKeyHasOtherCharacters() {
    assertRejectedKey("01jg3zk7v9m2qx4t8w6r5n0cb-", WRONG_CHARACTERS);
    assertRejectedKey("01jg3zk7v9m2q 4t8w6r5n0cbd", WRONG_CHARACTERS);
  }

  @Test
  void rejectJobWhenKeyHasAccentedLetters() {
    assertThatThrownBy(() -> new IdempotencyKey("01jg3zk7v9m2qx4t8w6r5n0cbé"))
        .isInstanceOf(BadRequestException.class)
        .hasMessage(WRONG_CHARACTERS);
  }

  private void assertRejectedKey(@Nullable String key, String message) {
    try (Response response = client.scheduleJob(key, FakeClient.letterTo("coco", Instant.now()))) {
      assertRejected(response, 400, message);
    }
  }

  private void assertAlreadyUsed(Response response) {
    long id = jdbi.withHandle(handle -> handle.createQuery("select job_id from job_payloads")
        .mapTo(long.class)
        .one());
    assertThat(response.getStatus()).isEqualTo(409);
    assertThat(response.readEntity(String.class)).isEqualTo("{\"job_id\":%d}".formatted(id));
  }

  private long count(String table) {
    return jdbi.withHandle(handle -> handle.createQuery("select count(*) from " + table)
        .mapTo(long.class)
        .one());
  }
}
