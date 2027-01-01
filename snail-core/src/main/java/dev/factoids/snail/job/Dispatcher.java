package dev.factoids.snail.job;

import dev.factoids.snail.config.SnailConfig;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.BeforeDestroyed;
import jakarta.enterprise.context.Initialized;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.interceptor.Interceptor;
import java.lang.invoke.MethodHandles;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.eclipse.microprofile.config.inject.ConfigProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

@ApplicationScoped
public class Dispatcher {

  private static final Logger logger =
      LoggerFactory.getLogger(MethodHandles.lookup().lookupClass());

  private final JobDao jobDao;
  private final Worker worker;
  private final JobMetrics metrics;
  private final SnailConfig config;
  private final Semaphore slots;
  private final ScheduledExecutorService scheduler;

  @Inject
  public Dispatcher(JobDao jobDao, Worker worker, JobMetrics metrics, @ConfigProperties SnailConfig config) {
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
      logger.warn("jobs still running after {}, they will run again", config.jobTimeout());
    }
  }

  @SuppressWarnings("FutureReturnValueIgnored")
  private void schedule(Runnable task) {
    scheduler.scheduleWithFixedDelay(
        () -> {
          try {
            task.run();
          } catch (Throwable e) {
            logger.error("dispatcher failed, trying again in {}", config.pollInterval(), e);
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
      logger.warn("expired jobs: {} retried, {} failed", retried, failed);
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
        logger.warn("job {} attempt {} finished after it expired, result ignored", job.id(), job.attempt());
      }
    } catch (Throwable e) {
      logger.error(
          "failed to save the result of job {} attempt {}, it will run again", job.id(), job.attempt(), e);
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
    boolean saved = jobDao.complete(job);
    metrics.completed(saved ? 1 : 0);
    return saved;
  }

  private boolean retry(Job job, RetryableException e) {
    logger.warn("job {} attempt {} failed, retrying in {}", job.id(), job.attempt(), e.rescheduleFor(), e);
    boolean saved = jobDao.retry(job, e.rescheduleFor());
    metrics.retried(saved ? 1 : 0);
    return saved;
  }

  private boolean fail(Job job, Throwable e) {
    logger.error("job {} attempt {} failed", job.id(), job.attempt(), e);
    boolean saved = jobDao.fail(job, e.toString().replace("\0", ""));
    metrics.failed(saved ? 1 : 0);
    return saved;
  }
}
