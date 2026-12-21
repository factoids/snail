package dev.factoids.snail.job;

import com.fasterxml.jackson.databind.JsonNode;
import org.jdbi.v3.json.Json;

public record Job(long id, @Json JsonNode payload, int attempt) {}
