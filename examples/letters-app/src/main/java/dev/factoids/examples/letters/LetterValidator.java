package dev.factoids.examples.letters;

import com.fasterxml.jackson.databind.JsonNode;
import dev.factoids.snail.job.Validator;
import dev.factoids.snail.util.ApiValidator;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class LetterValidator implements Validator {

  @Override
  public void validate(JsonNode payload) {
    ApiValidator.notEmpty(payload.path("recipient").asText(), "recipient must not be empty");
    ApiValidator.notEmpty(payload.path("body").asText(), "body must not be empty");
  }
}
