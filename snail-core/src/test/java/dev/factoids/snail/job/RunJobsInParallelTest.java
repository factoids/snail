package dev.factoids.snail.job;

import static org.assertj.core.api.Assertions.assertThat;

import dev.factoids.snail.db.FakeDatabase;
import io.helidon.microprofile.testing.AddConfig;
import io.helidon.microprofile.testing.AddConfigSource;
import io.helidon.microprofile.testing.junit5.HelidonTest;
import jakarta.inject.Inject;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import org.eclipse.microprofile.config.spi.ConfigSource;
import org.jdbi.v3.core.Jdbi;
import org.junit.jupiter.api.Test;

@HelidonTest
@AddConfig(key = "snail.parallelism", value = "2")
class RunJobsInParallelTest {

  @Inject
  FakeJobs jobs;

  @Inject
  FakeWorker worker;

  @Inject
  Jdbi jdbi;

  @AddConfigSource
  static ConfigSource database() {
    return new FakeDatabase();
  }

  @Test
  void runUpToParallelismJobsAtOnce() throws InterruptedException {
    AtomicInteger running = new AtomicInteger();
    AtomicInteger most = new AtomicInteger();
    CountDownLatch bothRunning = new CountDownLatch(2);
    worker.behaveAs(_ -> {
      most.accumulateAndGet(running.incrementAndGet(), Math::max);
      bothRunning.countDown();
      FakeWorker.await(bothRunning);
      FakeWorker.sleep(Duration.ofMillis(20));
      running.decrementAndGet();
    });
    List<Long> ids = new ArrayList<>();

    for (int i = 0; i < 20; i++) {
      ids.add(jobs.store("quick"));
    }

    for (long id : ids) {
      jobs.await(id, "completed_jobs where attempt = 1");
    }
    assertThat(most).hasValue(2);
  }

  @Test
  void runOtherJobsWhileOneIsSlow() throws InterruptedException {
    CountDownLatch finish = new CountDownLatch(1);
    worker.behaveAs(job -> {
      if (FakeJobs.isNamed(job, "slow")) {
        FakeWorker.await(finish);
      }
    });
    long slow = jobs.store("slow");

    for (int i = 0; i < 5; i++) {
      jobs.await(jobs.store("quick"), "completed_jobs where attempt = 1");
    }

    assertThat(jobs.exists(slow, "in_progress_jobs where attempt = 1")).isTrue();
    finish.countDown();
    jobs.await(slow, "completed_jobs where attempt = 1");
  }

  @Test
  void keepRunningJobsAfterErrors() throws InterruptedException {
    worker.behaveAs(_ -> {
      throw new NoClassDefFoundError("missing");
    });

    for (int i = 0; i < 3; i++) {
      jobs.await(
          jobs.store("letter"),
          "failed_jobs where attempt = 1 and error like '%NoClassDefFoundError: missing'");
    }
  }

  @Test
  void keepRunningJobsAfterDatabaseFailure() throws InterruptedException {
    jdbi.useHandle(handle -> handle.execute("alter table jobs rename to unavailable_jobs"));
    Thread.sleep(Duration.ofMillis(300));
    jdbi.useHandle(handle -> handle.execute("alter table unavailable_jobs rename to jobs"));
    CountDownLatch bothRunning = new CountDownLatch(2);
    worker.behaveAs(_ -> {
      bothRunning.countDown();
      FakeWorker.await(bothRunning);
    });

    long first = jobs.store("quick");
    long second = jobs.store("quick");

    jobs.await(first, "completed_jobs where attempt = 1");
    jobs.await(second, "completed_jobs where attempt = 1");
  }
}
