package dev.factoids.snail.job;

import dev.factoids.snail.config.SnailConfig;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.BeforeDestroyed;
import jakarta.enterprise.context.Initialized;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.interceptor.Interceptor;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.eclipse.microprofile.config.inject.ConfigProperties;
import org.slf4j.MDC;

@ApplicationScoped
public class Dispatcher {

  private final JobDao jobDao;
  private final Worker worker;
  private final JobMetrics metrics;
  private final SnailConfig config;
  private final Semaphore slots;
  private final ScheduledExecutorService scheduler;
  private final EventListener eventListener;

  @Inject
  public Dispatcher(
      JobDao jobDao,
      Worker worker,
      JobMetrics metrics,
      @ConfigProperties SnailConfig config,
      EventListener eventListener) {
    this.jobDao = jobDao;
    this.worker = worker;
    this.metrics = metrics;
    this.config = config;
    this.slots = new Semaphore(config.parallelism());
    this.scheduler = Executors.newScheduledThreadPool(
        2,
        Thread.ofPlatform()
            .name("%s-dispatcher-".formatted(config.appName()), 1)
            .factory());
    this.eventListener = eventListener;
  }

  void start(
      @Observes @Priority(Interceptor.Priority.PLATFORM_AFTER + 200) @Initialized(ApplicationScoped.class)
          Object event) {
    if (config.parallelism() > 0) {
      schedule(this::handleTimedOutJobs);
      schedule(this::dispatch);
    }
  }

  void stop(@Observes @BeforeDestroyed(ApplicationScoped.class) Object event) throws InterruptedException {
    scheduler.shutdown();
    if (slots.tryAcquire(config.parallelism(), config.jobTimeout().toMillis(), TimeUnit.MILLISECONDS)) {
      slots.release(config.parallelism());
    } else {
      eventListener.shutdownTimedOut(new EventListener.ShutdownTimedOut(config.jobTimeout()));
    }
  }

  @SuppressWarnings("FutureReturnValueIgnored")
  private void schedule(Runnable task) {
    scheduler.scheduleWithFixedDelay(
        () -> {
          try {
            task.run();
          } catch (Throwable e) {
            eventListener.pollFailed(new EventListener.PollFailed(config.pollInterval()), e);
          }
        },
        0,
        config.pollInterval().toMillis(),
        TimeUnit.MILLISECONDS);
  }

  private void handleTimedOutJobs() {
    int retried = jobDao.retryTimedOut(config.maxAttempts());
    int failed = jobDao.failTimedOut(config.maxAttempts());
    metrics.retried(retried);
    metrics.failed(failed);
    if (retried + failed > 0) {
      eventListener.jobsTimedOut(new EventListener.JobsTimedOut(retried, failed));
    }
  }

  private void dispatch() {
    while (true) {
      List<Job> jobs = claimForFreeSlots();
      if (jobs.isEmpty()) {
        return;
      }
      for (Job job : jobs) {
        Thread.ofVirtual()
            .name("%s-job-".formatted(config.appName()) + job.id())
            .start(() -> run(job));
      }
    }
  }

  private List<Job> claimForFreeSlots() {
    slots.acquireUninterruptibly();
    int free = slots.drainPermits() + 1;
    int claimed = 0;
    try {
      if (scheduler.isShutdown()) {
        return List.of();
      }
      List<Job> jobs = jobDao.claim(free, config.jobTimeout());
      claimed = jobs.size();
      return jobs;
    } finally {
      slots.release(free - claimed);
    }
  }

  private void run(Job job) {
    try {
      MDC.put("job_id", Long.toString(job.id()));
      if (!execute(job)) {
        eventListener.jobFinishedAfterTimeout(
            new EventListener.Event.JobFinishedAfterTimeout(job.id(), job.attempt()));
      }
    } catch (Throwable e) {
      eventListener.jobResultLost(new EventListener.Event.JobResultLost(job.id(), job.attempt()), e);
    } finally {
      slots.release();
    }
  }

  private boolean execute(Job job) {
    try (var _ = metrics.time()) {
      worker.execute(job);
    } catch (RetryableException e) {
      return job.attempt() < config.maxAttempts() ? retry(job, e) : fail(job, e);
    } catch (Throwable e) {
      return fail(job, e);
    }
    // false if we lost the race with handleTimedOutJobs, in this or another instance of the app
    boolean saved = jobDao.complete(job);
    metrics.completed(saved ? 1 : 0);
    return saved;
  }

  private boolean retry(Job job, RetryableException e) {
    // false if we lost the race with handleTimedOutJobs, in this or another instance of the app
    boolean saved = jobDao.retry(job, e.rescheduleFor());
    metrics.retried(saved ? 1 : 0);
    if (saved) {
      eventListener.jobRescheduled(
          new EventListener.Event.JobRescheduled(job.id(), job.attempt(), e.rescheduleFor()), e);
    }
    return saved;
  }

  private boolean fail(Job job, Throwable e) {
    // false if we lost the race with handleTimedOutJobs, in this or another instance of the app
    boolean saved = jobDao.fail(job, e.toString().replace("\0", ""));
    metrics.failed(saved ? 1 : 0);
    if (saved) {
      eventListener.jobFailed(new EventListener.Event.JobFailed(job.id(), job.attempt()), e);
    }
    return saved;
  }
}
