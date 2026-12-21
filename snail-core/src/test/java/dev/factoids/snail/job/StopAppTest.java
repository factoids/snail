package dev.factoids.snail.job;

import static org.assertj.core.api.Assertions.assertThat;

import dev.factoids.snail.db.FakeDatabase;
import io.helidon.microprofile.testing.AddConfig;
import io.helidon.microprofile.testing.AddConfigSource;
import io.helidon.microprofile.testing.junit5.HelidonTest;
import jakarta.inject.Inject;
import java.time.Duration;
import org.eclipse.microprofile.config.spi.ConfigSource;
import org.junit.jupiter.api.Test;

@HelidonTest
@AddConfig(key = "snail.parallelism", value = "1")
class StopAppTest {

  @Inject
  FakeJobs jobs;

  @Inject
  FakeWorker worker;

  @Inject
  Dispatcher dispatcher;

  @AddConfigSource
  static ConfigSource database() {
    return new FakeDatabase();
  }

  @Test
  void finishRunningJobAndStartNoOther() throws InterruptedException {
    worker.behaveAs(_ -> FakeWorker.sleep(Duration.ofMillis(500)));
    long running = jobs.store("running");
    jobs.await(running, "in_progress_jobs where attempt = 1");
    long waiting = jobs.store("waiting");

    dispatcher.stop(new Object());

    assertThat(jobs.exists(running, "completed_jobs where attempt = 1")).isTrue();
    Thread.sleep(Duration.ofMillis(200));
    assertThat(jobs.exists(waiting, "jobs where attempt = 1")).isTrue();
  }
}
