package dev.factoids.snail.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import dev.factoids.snail.util.IdempotencyKey;
import jakarta.enterprise.context.Dependent;
import jakarta.inject.Inject;
import java.time.Duration;
import java.time.Instant;
import org.jdbi.v3.core.Jdbi;

@Dependent
public class FakeJobs {

  private final Jdbi jdbi;
  private final JobDao jobDao;

  @Inject
  public FakeJobs(Jdbi jdbi, JobDao jobDao) {
    this.jdbi = jdbi;
    this.jobDao = jobDao;
  }

  static boolean isNamed(Job job, String name) {
    return job.payload().path("name").asText().equals(name);
  }

  long store(String name) {
    return store(name, Instant.now());
  }

  long store(String name, Instant scheduledAt) {
    return jobDao.store(
            new IdempotencyKey(FakeClient.newKey()),
            scheduledAt,
            JsonNodeFactory.instance.objectNode().put("name", name))
        .orElseThrow();
  }

  long storeAbandoned(int attempt) {
    return jdbi.withHandle(handle -> handle.createQuery("""
with payload as (
insert into job_payloads (idempotency_key, payload) values (:key, '{}') returning job_id
)
insert into in_progress_jobs (job_id, attempt, started_at, expires_at)
select job_id, :attempt, now() - interval '1 hour', now() from payload returning job_id
""")
        .bind("key", FakeClient.newKey())
        .bind("attempt", attempt)
        .mapTo(long.class)
        .one());
  }

  void timeOut(long id) {
    jdbi.useHandle(handle -> handle.execute("update in_progress_jobs set expires_at = now() where job_id = ?", id));
  }

  boolean exists(long id, String table) {
    return jdbi.withHandle(
        handle -> handle.createQuery("select exists(select 1 from %s and job_id = :id)".formatted(table))
            .bind("id", id)
            .mapTo(boolean.class)
            .one());
  }

  void await(long id, String table) throws InterruptedException {
    Instant deadline = Instant.now().plusSeconds(10);
    while (!exists(id, table)) {
      if (Instant.now().isAfter(deadline)) {
        fail("job %d never reached %s".formatted(id, table));
      }
      Thread.sleep(Duration.ofMillis(10));
    }
    assertThat(countTables(id)).isOne();
  }

  private int countTables(long id) {
    return jdbi.withHandle(handle ->
        handle.createQuery("""
select count(*) from (
select job_id from jobs
union all select job_id from in_progress_jobs
union all select job_id from completed_jobs
union all select job_id from failed_jobs
) as tables where job_id = :id
""").bind("id", id).mapTo(int.class).one());
  }
}
