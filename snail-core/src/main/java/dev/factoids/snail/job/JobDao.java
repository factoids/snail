package dev.factoids.snail.job;

import com.fasterxml.jackson.databind.JsonNode;
import dev.factoids.snail.util.IdempotencyKey;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.jdbi.v3.json.Json;
import org.jdbi.v3.sqlobject.customizer.BindMethods;
import org.jdbi.v3.sqlobject.statement.SqlQuery;
import org.jdbi.v3.sqlobject.statement.SqlUpdate;

public interface JobDao {

  @SqlQuery("""
with stored as (
insert into job_payloads (idempotency_key, payload) values (:idempotencyKey, :payload)
on conflict (idempotency_key) do nothing returning job_id
)
insert into jobs (job_id, scheduled_at) select job_id, :scheduledAt from stored
returning job_id
""")
  Optional<Long> store(IdempotencyKey idempotencyKey, Instant scheduledAt, @Json JsonNode payload);

  @SqlQuery("select job_id from job_payloads where idempotency_key = :idempotencyKey")
  long findId(IdempotencyKey idempotencyKey);

  @SqlQuery("""
select job_id, 'waiting' as status, attempt, scheduled_at,
null::timestamptz as started_at, null::timestamptz as finished_at, null as error
from jobs where job_id = :id
union all
select job_id, 'in_progress', attempt, null, started_at, null, null
from in_progress_jobs where job_id = :id
union all
select job_id, 'completed', attempt, null, started_at, completed_at, null
from completed_jobs where job_id = :id
union all
select job_id, 'failed', attempt, null, started_at, failed_at, error
from failed_jobs where job_id = :id
""")
  Optional<JobStatus> findStatus(long id);

  @SqlQuery("""
with due as (
select job_id from jobs where scheduled_at <= now()
order by scheduled_at limit :limit for update skip locked
), claimed as (
delete from jobs using due where jobs.job_id = due.job_id returning jobs.job_id, jobs.attempt
), started as (
insert into in_progress_jobs (job_id, attempt, expires_at)
select job_id, attempt, now() + :timeout from claimed returning job_id, attempt
)
select job_id as id, payload, attempt from started join job_payloads using (job_id)
""")
  List<Job> claim(int limit, Duration timeout);

  @SqlUpdate("""
with done as (
delete from in_progress_jobs where job_id = :id and attempt = :attempt returning job_id, attempt, started_at
)
insert into completed_jobs (job_id, attempt, started_at) select job_id, attempt, started_at from done
""")
  boolean complete(@BindMethods Job job);

  @SqlUpdate("""
with done as (
delete from in_progress_jobs where job_id = :id and attempt = :attempt returning job_id, attempt
)
insert into jobs (job_id, attempt, scheduled_at) select job_id, attempt + 1, now() + :rescheduleFor from done
""")
  boolean retry(@BindMethods Job job, Duration rescheduleFor);

  @SqlUpdate("""
with done as (
delete from in_progress_jobs where job_id = :id and attempt = :attempt returning job_id, attempt, started_at
)
insert into failed_jobs (job_id, attempt, started_at, error) select job_id, attempt, started_at, :error from done
""")
  boolean fail(@BindMethods Job job, String error);

  @SqlUpdate("""
with expired as (
delete from in_progress_jobs where expires_at <= now() and attempt < :maxAttempts returning job_id, attempt
)
insert into jobs (job_id, attempt, scheduled_at) select job_id, attempt + 1, now() from expired
""")
  int retryTimedOut(int maxAttempts);

  @SqlUpdate("""
with expired as (
delete from in_progress_jobs where expires_at <= now() and attempt >= :maxAttempts returning job_id, attempt, started_at
)
insert into failed_jobs (job_id, attempt, started_at, error) select job_id, attempt, started_at, 'timed out' from expired
""")
  int failTimedOut(int maxAttempts);

  @SqlQuery("select count(*) from jobs where scheduled_at <= now()")
  long countDue();

  @SqlQuery("select greatest(extract(epoch from now() - min(scheduled_at)), 0) from jobs")
  double oldestDueSeconds();
}
