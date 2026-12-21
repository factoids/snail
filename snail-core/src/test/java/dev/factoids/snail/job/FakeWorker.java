package dev.factoids.snail.job;

import jakarta.enterprise.context.ApplicationScoped;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

@ApplicationScoped
public class FakeWorker implements Worker {

  private final AtomicReference<Worker> behaviour = new AtomicReference<>(_ -> {});

  @Override
  public void execute(Job job) throws RetryableException {
    behaviour.get().execute(job);
  }

  public void behaveAs(Worker worker) {
    behaviour.set(worker);
  }

  static void await(CountDownLatch latch) {
    try {
      if (!latch.await(10, TimeUnit.SECONDS)) {
        throw new IllegalStateException("nobody released the latch");
      }
    } catch (InterruptedException e) {
      throw new IllegalStateException(e);
    }
  }

  static void sleep(Duration duration) {
    try {
      Thread.sleep(duration);
    } catch (InterruptedException e) {
      throw new IllegalStateException(e);
    }
  }
}
