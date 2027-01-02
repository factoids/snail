package dev.factoids.snail.job;

import jakarta.enterprise.context.ApplicationScoped;
import java.lang.invoke.MethodHandles;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public interface EventListener {

  void jobStored(Event.JobStored job);

  void jobRescheduled(Event.JobRescheduled job, Throwable cause);

  void jobFailed(Event.JobFailed job, Throwable cause);

  void jobFinishedAfterTimeout(Event.JobFinishedAfterTimeout job);

  void jobResultLost(Event.JobResultLost job, Throwable cause);

  void jobsTimedOut(JobsTimedOut event);

  void shutdownTimedOut(ShutdownTimedOut event);

  void pollFailed(PollFailed event, Throwable cause);

  @ApplicationScoped
  class Logging implements EventListener {

    private static final Logger logger =
        LoggerFactory.getLogger(MethodHandles.lookup().lookupClass());

    @Override
    public void jobStored(Event.JobStored job) {
      logger.info("event=job_stored job_id={} scheduled_at={}", job.jobId(), job.scheduledAt());
    }

    @Override
    public void jobRescheduled(Event.JobRescheduled job, Throwable cause) {
      logger.atWarn()
          .setCause(cause)
          .log(
              "event=job_rescheduled job_id={} attempt={} reschedule_for={}",
              job.jobId(),
              job.attempt(),
              job.rescheduleFor());
    }

    @Override
    public void jobFailed(Event.JobFailed job, Throwable cause) {
      logger.atError().setCause(cause).log("event=job_failed job_id={} attempt={}", job.jobId(), job.attempt());
    }

    @Override
    public void jobFinishedAfterTimeout(Event.JobFinishedAfterTimeout job) {
      logger.warn("event=job_finished_after_timeout job_id={} attempt={}", job.jobId(), job.attempt());
    }

    @Override
    public void jobResultLost(Event.JobResultLost job, Throwable cause) {
      logger.atError()
          .setCause(cause)
          .log("event=job_result_lost job_id={} attempt={}", job.jobId(), job.attempt());
    }

    @Override
    public void jobsTimedOut(JobsTimedOut event) {
      logger.warn("event=jobs_timed_out retried={} failed={}", event.retried(), event.failed());
    }

    @Override
    public void shutdownTimedOut(ShutdownTimedOut event) {
      logger.warn("event=shutdown_timed_out job_timeout={}", event.jobTimeout());
    }

    @Override
    public void pollFailed(PollFailed event, Throwable cause) {
      logger.atError().setCause(cause).log("event=poll_failed retry_in={}", event.retryIn());
    }
  }

  interface Event {
    long jobId();

    record JobStored(long jobId, Instant scheduledAt) implements Event {}

    record JobRescheduled(long jobId, int attempt, Duration rescheduleFor) implements Event {}

    record JobFailed(long jobId, int attempt) implements Event {}

    record JobFinishedAfterTimeout(long jobId, int attempt) implements Event {}

    record JobResultLost(long jobId, int attempt) implements Event {}
  }

  record JobsTimedOut(int retried, int failed) {}

  record ShutdownTimedOut(Duration jobTimeout) {}

  record PollFailed(Duration retryIn) {}
}
