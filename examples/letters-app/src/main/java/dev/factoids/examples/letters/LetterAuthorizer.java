package dev.factoids.examples.letters;

import dev.factoids.snail.auth.Authorizer;
import dev.factoids.snail.auth.User;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.ForbiddenException;

@ApplicationScoped
public class LetterAuthorizer implements Authorizer {

  @Override
  public void authorize(User user) {
    if (!user.roles().contains("letters:write")) {
      throw new ForbiddenException("letters:write role required");
    }
  }
}
