package dev.factoids.snail.job;

import java.time.Duration;

public class RetryableException extends Exception {

  private final Duration rescheduleFor;

  public RetryableException(String message, Duration rescheduleFor) {
    super(message);
    this.rescheduleFor = rescheduleFor;
  }

  public RetryableException(String message, Duration rescheduleFor, Throwable cause) {
    super(message, cause);
    this.rescheduleFor = rescheduleFor;
  }

  public Duration rescheduleFor() {
    return rescheduleFor;
  }
}
