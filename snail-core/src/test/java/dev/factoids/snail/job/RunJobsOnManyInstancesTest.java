package dev.factoids.snail.job;

import static org.assertj.core.api.Assertions.assertThat;

import dev.factoids.snail.db.FakeDatabase;
import io.helidon.microprofile.testing.AddConfigSource;
import io.helidon.microprofile.testing.junit5.HelidonTest;
import jakarta.inject.Inject;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import org.eclipse.microprofile.config.spi.ConfigSource;
import org.junit.jupiter.api.Test;

@HelidonTest
class RunJobsOnManyInstancesTest {

  @Inject
  FakeJobs jobs;

  @Inject
  JobDao jobDao;

  @AddConfigSource
  static ConfigSource database() {
    return new FakeDatabase();
  }

  @Test
  void runEveryJobOnce() throws ExecutionException, InterruptedException {
    Instant now = Instant.now();
    List<Long> stored =
        IntStream.range(0, 200).mapToObj(_ -> jobs.store("letter", now)).toList();
    List<Long> claimed = new ArrayList<>();

    try (ExecutorService executor = Executors.newFixedThreadPool(3)) {
      List<Future<List<Long>>> instances = IntStream.range(0, 3)
          .mapToObj(_ -> executor.submit(this::claimUntilEmpty))
          .toList();
      for (Future<List<Long>> instance : instances) {
        claimed.addAll(instance.get());
      }
    }

    assertThat(claimed).containsExactlyInAnyOrderElementsOf(stored);
  }

  private List<Long> claimUntilEmpty() {
    List<Long> ids = new ArrayList<>();
    List<Job> claimed;
    do {
      claimed = jobDao.claim(5, Duration.ofMinutes(5));
      claimed.forEach(job -> ids.add(job.id()));
    } while (!claimed.isEmpty());
    return ids;
  }
}
