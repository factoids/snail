package dev.factoids.snail.job;

import static org.assertj.core.api.Assertions.assertThat;

import dev.factoids.snail.db.FakeDatabase;
import io.helidon.microprofile.testing.AddConfigSource;
import io.helidon.microprofile.testing.Socket;
import io.helidon.microprofile.testing.junit5.HelidonTest;
import jakarta.inject.Inject;
import jakarta.ws.rs.client.WebTarget;
import java.time.Instant;
import org.eclipse.microprofile.config.spi.ConfigSource;
import org.jdbi.v3.core.Jdbi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@HelidonTest
class MonitorWaitingJobsTest {

  @Inject
  @Socket("admin")
  WebTarget admin;

  @Inject
  FakeJobs jobs;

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
  void happyPath() {
    assertNoneWaiting();

    jobs.store("letter", Instant.now().minusSeconds(30));
    jobs.store("letter", Instant.now().minusSeconds(90));

    assertThat(FakeClient.metrics(admin))
        .containsEntry("snail_due_jobs", 2.0)
        .hasEntrySatisfying(
            "snail_oldest_due_job_seconds", age -> assertThat(age).isBetween(90.0, 100.0));
  }

  @Test
  void ignoreJobsThatAreNotDue() {
    jobs.store("letter", Instant.now().plusSeconds(60));

    assertNoneWaiting();
  }

  private void assertNoneWaiting() {
    assertThat(FakeClient.metrics(admin))
        .containsEntry("snail_due_jobs", 0.0)
        .containsEntry("snail_oldest_due_job_seconds", 0.0);
  }
}
