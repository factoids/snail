package dev.factoids.snail.job;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import dev.factoids.snail.db.FakeDatabase;
import io.helidon.microprofile.testing.AddConfig;
import io.helidon.microprofile.testing.AddConfigSource;
import io.helidon.microprofile.testing.junit5.HelidonTest;
import jakarta.inject.Inject;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.eclipse.microprofile.config.spi.ConfigSource;
import org.junit.jupiter.api.Test;

@HelidonTest
@AddConfig(key = "snail.parallelism", value = "1")
@AddConfig(key = "snail.max-attempts", value = "2")
class RetryJobTest {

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
    List<Job> started = new CopyOnWriteArrayList<>();
    worker.behaveAs(job -> {
      started.add(job);
      if (job.attempt() == 1) {
        throw new RetryableException("printer offline", Duration.ZERO);
      }
    });

    long id = jobs.store("letter");

    jobs.await(id, "completed_jobs where attempt = 2");
    JsonNode payload = JsonNodeFactory.instance.objectNode().put("name", "letter");
    assertThat(started).containsExactly(new Job(id, payload, 1), new Job(id, payload, 2));
  }

  @Test
  void waitForDelay() throws InterruptedException {
    worker.behaveAs(_ -> {
      throw new RetryableException("printer offline", Duration.ofHours(2));
    });

    long id = jobs.store("letter");

    jobs.await(
        id,
        "jobs where attempt = 2 and scheduled_at between now() + interval '119 minutes'"
            + " and now() + interval '2 hours'");
  }

  @Test
  void failJobWhenAttemptsRunOut() throws InterruptedException {
    worker.behaveAs(_ -> {
      throw new RetryableException("printer offline", Duration.ZERO);
    });

    long id = jobs.store("letter");

    jobs.await(id, "failed_jobs where attempt = 2 and error like '%RetryableException: printer offline'");
  }

  @Test
  void keepCause() {
    IOException cause = new IOException("connection reset");

    RetryableException exception = new RetryableException("printer offline", Duration.ofMinutes(5), cause);

    assertThat(exception).hasMessage("printer offline").hasCause(cause);
    assertThat(exception.rescheduleFor()).isEqualTo(Duration.ofMinutes(5));
  }
}
