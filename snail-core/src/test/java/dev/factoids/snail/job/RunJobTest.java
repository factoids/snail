package dev.factoids.snail.job;

import static dev.factoids.snail.job.FakeWorker.await;
import static org.assertj.core.api.Assertions.assertThat;

import dev.factoids.snail.db.FakeDatabase;
import io.helidon.microprofile.testing.AddConfig;
import io.helidon.microprofile.testing.AddConfigSource;
import io.helidon.microprofile.testing.junit5.HelidonTest;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.eclipse.microprofile.config.spi.ConfigSource;
import org.junit.jupiter.api.Test;

@HelidonTest
@AddConfig(key = "snail.parallelism", value = "1")
class RunJobTest {

  @Inject
  FakeClient client;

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
    CompletableFuture<Job> started = new CompletableFuture<>();
    worker.behaveAs(started::complete);

    try (Response response = client.scheduleJob(FakeClient.letterTo("coco", Instant.now()))) {
      Job job = started.orTimeout(10, TimeUnit.SECONDS).join();
      assertThat(response.readEntity(String.class)).isEqualTo("{\"job_id\":%d}".formatted(job.id()));
      assertThat(job.payload()).hasToString("{\"recipient\":\"coco\"}");
      assertThat(job.attempt()).isOne();
      jobs.await(job.id(), "completed_jobs where attempt = 1");
    }
  }

  @Test
  void waitUntilJobIsDue() throws InterruptedException {
    worker.behaveAs(_ -> {});
    Instant scheduledAt = Instant.now().plusMillis(500).truncatedTo(ChronoUnit.MILLIS);

    long id = jobs.store("later", scheduledAt);

    jobs.await(id, "completed_jobs where started_at >= '%s'".formatted(scheduledAt));
  }

  @Test
  void runOldestJobFirst() throws InterruptedException {
    CountDownLatch finish = new CountDownLatch(1);
    List<Long> started = new CopyOnWriteArrayList<>();
    worker.behaveAs(job -> {
      started.add(job.id());
      await(finish);
    });
    Instant now = Instant.now();
    long running = jobs.store("running", now);
    jobs.await(running, "in_progress_jobs where attempt = 1");

    long newest = jobs.store("newest", now.minusSeconds(10));
    long oldest = jobs.store("oldest", now.minusSeconds(30));
    long middle = jobs.store("middle", now.minusSeconds(20));
    finish.countDown();

    jobs.await(newest, "completed_jobs where attempt = 1");
    assertThat(started).containsExactly(running, oldest, middle, newest);
  }

  @Test
  void keepDecimalsInPayload() {
    CompletableFuture<Job> started = new CompletableFuture<>();
    worker.behaveAs(started::complete);
    String payload = "{\"digits\":12345678901234567.89,\"zeros\":100.0,\"huge\":1E+400}";

    client.scheduleJob("{\"scheduled_at\":\"%s\",\"payload\":%s}".formatted(Instant.now(), payload))
        .close();

    assertThat(started.orTimeout(10, TimeUnit.SECONDS).join().payload()).hasToString(payload);
  }

  @Test
  void failJobWhenWorkerThrows() throws InterruptedException {
    worker.behaveAs(_ -> {
      throw new IllegalStateException("boom");
    });

    long id = jobs.store("letter");

    jobs.await(id, "failed_jobs where attempt = 1 and error = 'java.lang.IllegalStateException: boom'");
  }

  @Test
  void failJobWhenErrorHasNulCharacter() throws InterruptedException {
    worker.behaveAs(_ -> {
      throw new IllegalStateException("bo\0om");
    });

    long id = jobs.store("letter");

    jobs.await(id, "failed_jobs where attempt = 1 and error = 'java.lang.IllegalStateException: boom'");
  }
}
