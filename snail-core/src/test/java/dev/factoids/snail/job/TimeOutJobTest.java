package dev.factoids.snail.job;

import static dev.factoids.snail.job.FakeWorker.await;
import static org.assertj.core.api.Assertions.assertThat;

import dev.factoids.snail.db.FakeDatabase;
import io.helidon.microprofile.testing.AddConfig;
import io.helidon.microprofile.testing.AddConfigSource;
import io.helidon.microprofile.testing.junit5.HelidonTest;
import jakarta.inject.Inject;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import org.eclipse.microprofile.config.spi.ConfigSource;
import org.junit.jupiter.api.Test;

@HelidonTest
@AddConfig(key = "snail.parallelism", value = "2")
@AddConfig(key = "snail.max-attempts", value = "2")
@AddConfig(key = "snail.job-timeout", value = "PT20S")
class TimeOutJobTest {

  @Inject
  FakeJobs jobs;

  @Inject
  FakeWorker worker;

  @AddConfigSource
  static ConfigSource database() {
    return new FakeDatabase();
  }

  @Test
  void runJobAgainAfterTimeout() throws InterruptedException {
    CountDownLatch finish = new CountDownLatch(1);
    worker.behaveAs(job -> {
      if (job.attempt() == 1) {
        await(finish);
      }
    });
    long id = jobs.store("slow");
    jobs.await(id, "in_progress_jobs where attempt = 1");

    jobs.timeOut(id);

    jobs.await(id, "completed_jobs where attempt = 2");
    finish.countDown();
  }

  @Test
  void failJobWhenAttemptsRunOutWhileAllSlotsAreBusy() throws InterruptedException {
    CountDownLatch finish = new CountDownLatch(1);
    worker.behaveAs(_ -> await(finish));
    long first = jobs.store("slow");
    long second = jobs.store("slow");
    jobs.await(first, "in_progress_jobs where attempt = 1");
    jobs.await(second, "in_progress_jobs where attempt = 1");

    long abandoned = jobs.storeAbandoned(2);

    jobs.await(
        abandoned,
        "failed_jobs where attempt = 2 and error = 'timed out' and failed_at >= started_at + interval '1 hour'");
    assertThat(jobs.exists(first, "in_progress_jobs where attempt = 1")).isTrue();
    assertThat(jobs.exists(second, "in_progress_jobs where attempt = 1")).isTrue();
    finish.countDown();
    jobs.await(first, "completed_jobs where attempt = 1");
    jobs.await(second, "completed_jobs where attempt = 1");
  }

  @Test
  void keepJobRunningBeforeTimeout() throws InterruptedException {
    CountDownLatch finish = new CountDownLatch(1);
    worker.behaveAs(job -> {
      if (FakeJobs.isNamed(job, "last attempt") && job.attempt() == 1) {
        throw new RetryableException("printer offline", Duration.ZERO);
      }
      await(finish);
    });
    long first = jobs.store("first attempt");
    long last = jobs.store("last attempt");
    jobs.await(first, "in_progress_jobs where attempt = 1 and expires_at = started_at + interval '20 seconds'");
    jobs.await(last, "in_progress_jobs where attempt = 2 and expires_at = started_at + interval '20 seconds'");

    jobs.await(jobs.storeAbandoned(1), "jobs where attempt = 2");
    jobs.await(jobs.storeAbandoned(2), "failed_jobs where attempt = 2");

    assertThat(jobs.exists(first, "in_progress_jobs where attempt = 1")).isTrue();
    assertThat(jobs.exists(last, "in_progress_jobs where attempt = 2")).isTrue();
    finish.countDown();
    jobs.await(first, "completed_jobs where attempt = 1");
    jobs.await(last, "completed_jobs where attempt = 2");
  }

  @Test
  void ignoreLateSuccess() throws InterruptedException {
    assertLateResultIsIgnored(_ -> {});
  }

  @Test
  void ignoreLateRetry() throws InterruptedException {
    assertLateResultIsIgnored(_ -> {
      throw new RetryableException("late", Duration.ZERO);
    });
  }

  @Test
  void ignoreLateFailure() throws InterruptedException {
    assertLateResultIsIgnored(_ -> {
      throw new IllegalStateException("late");
    });
  }

  private void assertLateResultIsIgnored(Worker lateResult) throws InterruptedException {
    CountDownLatch finishFirstAttempt = new CountDownLatch(1);
    CountDownLatch finishSecondAttempt = new CountDownLatch(1);
    worker.behaveAs(job -> {
      if (FakeJobs.isNamed(job, "quick")) {
        return;
      }
      if (job.attempt() == 1) {
        await(finishFirstAttempt);
        lateResult.execute(job);
      } else {
        await(finishSecondAttempt);
      }
    });
    long id = jobs.store("slow");
    jobs.await(id, "in_progress_jobs where attempt = 1");
    jobs.timeOut(id);
    jobs.await(id, "in_progress_jobs where attempt = 2");
    long quick = jobs.store("quick");

    finishFirstAttempt.countDown();

    jobs.await(quick, "completed_jobs where attempt = 1");
    assertThat(jobs.exists(id, "in_progress_jobs where attempt = 2")).isTrue();
    finishSecondAttempt.countDown();
    jobs.await(id, "completed_jobs where attempt = 2");
  }
}
