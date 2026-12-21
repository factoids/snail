package dev.factoids.snail.util;

import jakarta.ws.rs.BadRequestException;
import java.util.regex.Pattern;

public record IdempotencyKey(String value) {

  private static final Pattern LOWER_CASE_LETTERS_AND_DIGITS = Pattern.compile("[a-z0-9]*");

  public IdempotencyKey {
    ApiValidator.notEmpty(value, "Idempotency-Key header must not be empty");
    if (value.length() != 26) {
      throw new BadRequestException("Idempotency-Key header must be 26 characters long");
    }
    if (!LOWER_CASE_LETTERS_AND_DIGITS.matcher(value).matches()) {
      throw new BadRequestException("Idempotency-Key header must contain only lower case letters and digits");
    }
  }

  @Override
  public String toString() {
    return value;
  }
}
