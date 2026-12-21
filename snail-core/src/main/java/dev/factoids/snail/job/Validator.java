package dev.factoids.snail.job;

import com.fasterxml.jackson.databind.JsonNode;

public interface Validator {

  void validate(JsonNode payload);
}
