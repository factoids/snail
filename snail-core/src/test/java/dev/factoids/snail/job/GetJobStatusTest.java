package dev.factoids.snail.job;

import static dev.factoids.snail.job.FakeClient.assertRejected;
import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.factoids.snail.auth.FakeJwt;
import dev.factoids.snail.db.FakeDatabase;
import io.helidon.microprofile.testing.AddConfigSource;
import io.helidon.microprofile.testing.junit5.HelidonTest;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.eclipse.microprofile.config.spi.ConfigSource;
import org.jdbi.v3.core.Jdbi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@HelidonTest
class GetJobStatusTest {

  private static final Duration TIMEOUT = Duration.ofMinutes(5);

  @Inject
  FakeClient client;

  @Inject
  JobDao jobDao;

  @Inject
  Jdbi jdbi;

  @Inject
  ObjectMapper mapper;

  @AddConfigSource
  static ConfigSource database() {
    return new FakeDatabase();
  }

  @BeforeEach
  void emptyTables() {
    jdbi.useHandle(handle -> handle.execute("truncate job_payloads cascade"));
  }

  @Test
  void happyPath() {
    Instant scheduledAt = Instant.now().truncatedTo(ChronoUnit.SECONDS);
    long id = scheduleJob(scheduledAt);

    try (Response response = client.getJobStatus(id)) {
      assertThat(response.getStatus()).isEqualTo(200);
      assertThat(response.readEntity(String.class))
          .isEqualTo("{\"job_id\":%d,\"status\":\"waiting\",\"attempt\":1,\"scheduled_at\":\"%s\","
                  .formatted(id, scheduledAt)
              + "\"started_at\":null,\"finished_at\":null,\"error\":null}");
    }
  }

  @Test
  void showJobInProgress() throws JsonProcessingException {
    Job job = startJob();

    Instant started = instant("select started_at from in_progress_jobs");
    assertThat(statusOf(job)).isEqualTo(new JobStatus(job.id(), "in_progress", 1, null, started, null, null));
  }

  @Test
  void showRetriedJob() throws JsonProcessingException {
    Job job = startJob();
    jobDao.retry(job, Duration.ofHours(1));

    Instant rescheduled = instant("select scheduled_at from jobs");
    assertThat(statusOf(job)).isEqualTo(new JobStatus(job.id(), "waiting", 2, rescheduled, null, null, null));
  }

  @Test
  void showCompletedJob() throws JsonProcessingException {
    jobDao.retry(startJob(), Duration.ZERO);
    Job job = jobDao.claim(1, TIMEOUT).getFirst();
    Instant started = startedAnHourAgo();
    jobDao.complete(job);

    Instant completed = instant("select completed_at from completed_jobs");
    assertThat(statusOf(job)).isEqualTo(new JobStatus(job.id(), "completed", 2, null, started, completed, null));
  }

  @Test
  void showErrorOfFailedJob() throws JsonProcessingException {
    Job job = startJob();
    Instant started = startedAnHourAgo();
    jobDao.fail(job, "printer on fire");

    Instant failed = instant("select failed_at from failed_jobs");
    assertThat(statusOf(job))
        .isEqualTo(new JobStatus(job.id(), "failed", 1, null, started, failed, "printer on fire"));
  }

  @Test
  void returnNotFoundWhenJobDoesNotExist() {
    try (Response response = client.getJobStatus(4242)) {
      assertRejected(response, 404, "job 4242 not found");
    }
  }

  @Test
  void rejectRequestWhenUserHasNoRole() {
    try (Response response = client.getJobStatus(4242, FakeJwt.bearer(Map.of("roles", List.of())))) {
      assertRejected(response, 403, "missing role jobs");
    }
  }

  private long scheduleJob(Instant scheduledAt) {
    client.scheduleJob(FakeClient.letterTo("coco", scheduledAt)).close();
    return jdbi.withHandle(handle ->
        handle.createQuery("select job_id from jobs").mapTo(long.class).one());
  }

  private Job startJob() {
    scheduleJob(Instant.now());
    return jobDao.claim(1, TIMEOUT).getFirst();
  }

  private Instant startedAnHourAgo() {
    return instant("update in_progress_jobs set started_at = now() - interval '1 hour' returning started_at");
  }

  private JobStatus statusOf(Job job) throws JsonProcessingException {
    try (Response response = client.getJobStatus(job.id())) {
      return mapper.readValue(response.readEntity(String.class), JobStatus.class);
    }
  }

  private Instant instant(String query) {
    return jdbi.withHandle(
        handle -> handle.createQuery(query).mapTo(Instant.class).one());
  }
}
