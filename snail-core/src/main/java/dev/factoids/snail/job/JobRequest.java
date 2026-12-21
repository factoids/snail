package dev.factoids.snail.job;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.ws.rs.BadRequestException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

public record JobRequest(@JsonProperty("scheduled_at") Instant scheduledAt, JsonNode payload) {

  public JobRequest {
    if (payload == null || payload.isNull()) {
      throw new BadRequestException("payload must not be empty");
    }
    if (scheduledAt == null) {
      throw new BadRequestException("scheduled_at must not be null");
    }
    OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
    if (scheduledAt.isAfter(now.plusMonths(1).toInstant())) {
      throw new BadRequestException("scheduled_at must not be more than 1 month in the future");
    }
    if (scheduledAt.isBefore(now.minusMonths(1).toInstant())) {
      throw new BadRequestException("scheduled_at must not be more than 1 month in the past");
    }
  }
}
