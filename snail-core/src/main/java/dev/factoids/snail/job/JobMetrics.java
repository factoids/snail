package dev.factoids.snail.job;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.Initialized;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import org.eclipse.microprofile.metrics.Metadata;
import org.eclipse.microprofile.metrics.MetricRegistry;
import org.eclipse.microprofile.metrics.MetricUnits;
import org.eclipse.microprofile.metrics.Tag;
import org.eclipse.microprofile.metrics.Timer;

@ApplicationScoped
public class JobMetrics {

  private static final Metadata OLDEST_DUE = Metadata.builder()
      .withName("snail_oldest_due_job")
      .withUnit(MetricUnits.SECONDS)
      .withDescription("How long the oldest due job has been waiting")
      .build();
  private static final Metadata DUE = Metadata.builder()
      .withName("snail_due_jobs")
      .withDescription("Jobs that are due and waiting")
      .build();
  private static final Metadata JOBS = Metadata.builder()
      .withName("snail_jobs")
      .withDescription("Job attempts by result")
      .build();
  private static final Metadata DURATION = Metadata.builder()
      .withName("snail_job_duration")
      .withDescription("How long the worker takes")
      .build();

  private final MetricRegistry registry;
  private final JobDao jobDao;

  @Inject
  public JobMetrics(MetricRegistry registry, JobDao jobDao) {
    this.registry = registry;
    this.jobDao = jobDao;
  }

  void register(@Observes @Initialized(ApplicationScoped.class) Object event) {
    registry.gauge(OLDEST_DUE, jobDao::oldestDueSeconds);
    registry.gauge(DUE, jobDao::countDue);
    registry.timer(DURATION);
    completed(0);
    retried(0);
    failed(0);
  }

  Timer.Context time() {
    return registry.timer(DURATION).time();
  }

  void completed(int jobs) {
    count("completed", jobs);
  }

  void retried(int jobs) {
    count("retried", jobs);
  }

  void failed(int jobs) {
    count("failed", jobs);
  }

  private void count(String result, int jobs) {
    registry.counter(JOBS, new Tag("result", result)).inc(jobs);
  }
}
