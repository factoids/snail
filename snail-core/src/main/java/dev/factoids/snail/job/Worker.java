package dev.factoids.snail.job;

public interface Worker {

  void execute(Job job) throws RetryableException;
}
