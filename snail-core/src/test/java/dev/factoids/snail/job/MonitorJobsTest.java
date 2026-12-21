package dev.factoids.snail.job;

import static dev.factoids.snail.job.FakeWorker.await;
import static org.assertj.core.api.Assertions.assertThat;

import dev.factoids.snail.db.FakeDatabase;
import io.helidon.microprofile.testing.AddConfig;
import io.helidon.microprofile.testing.AddConfigSource;
import io.helidon.microprofile.testing.Socket;
import io.helidon.microprofile.testing.junit5.HelidonTest;
import jakarta.inject.Inject;
import jakarta.ws.rs.client.WebTarget;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import org.eclipse.microprofile.config.spi.ConfigSource;
import org.junit.jupiter.api.Test;

@HelidonTest
@AddConfig(key = "snail.parallelism", value = "1")
@AddConfig(key = "snail.max-attempts", value = "2")
class MonitorJobsTest {

  @Inject
  @Socket("admin")
  WebTarget admin;

  @Inject
  FakeJobs jobs;

  @Inject
  FakeWorker worker;

  @AddConfigSource
  static ConfigSource database() {
    return new FakeDatabase();
  }

  @Test
  void happyPath() throws InterruptedException {
    CountDownLatch finish = new CountDownLatch(1);
    worker.behaveAs(job -> {
      if (FakeJobs.isNamed(job, "retried") && job.attempt() == 1) {
        throw new RetryableException("printer offline", Duration.ZERO);
      }
      if (FakeJobs.isNamed(job, "failed")) {
        throw new IllegalStateException("boom");
      }
      if (FakeJobs.isNamed(job, "running")) {
        await(finish);
      }
    });
    assertThat(FakeClient.metrics(admin))
        .containsEntry("snail_jobs_total completed", 0.0)
        .containsEntry("snail_jobs_total retried", 0.0)
        .containsEntry("snail_jobs_total failed", 0.0)
        .containsEntry("snail_job_duration_seconds_count", 0.0);

    jobs.await(jobs.storeAbandoned(2), "failed_jobs where attempt = 2");
    jobs.await(jobs.storeAbandoned(1), "completed_jobs where attempt = 2");
    jobs.await(jobs.store("completed"), "completed_jobs where attempt = 1");
    jobs.await(jobs.store("retried"), "completed_jobs where attempt = 2");
    jobs.await(jobs.store("failed"), "failed_jobs where attempt = 1");
    jobs.await(jobs.store("running"), "in_progress_jobs where attempt = 1");

    assertThat(FakeClient.metrics(admin))
        .containsEntry("snail_jobs_total completed", 3.0)
        .containsEntry("snail_jobs_total retried", 2.0)
        .containsEntry("snail_jobs_total failed", 2.0)
        .containsEntry("snail_job_duration_seconds_count", 5.0);
    finish.countDown();
  }
}
