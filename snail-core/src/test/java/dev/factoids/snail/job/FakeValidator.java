package dev.factoids.snail.job;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class FakeValidator implements Validator {

  @Override
  public void validate(JsonNode payload) {}
}
