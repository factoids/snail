package dev.factoids.snail.util;

import jakarta.ws.rs.BadRequestException;

public final class ApiValidator {
  private ApiValidator() {}

  public static String notEmpty(String string, String message) {
    if (string == null || string.isBlank()) {
      throw new BadRequestException(message);
    }
    return string;
  }

  public static void notNull(Object object, String message) {
    if (object == null) {
      throw new BadRequestException(message);
    }
  }
}
