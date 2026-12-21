package dev.factoids.snail.job;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record JobStatus(
    long jobId,
    String status,
    int attempt,
    @Nullable Instant scheduledAt,
    @Nullable Instant startedAt,
    @Nullable Instant finishedAt,
    @Nullable String error) {}
