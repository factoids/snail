package dev.factoids.snail.auth;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.ForbiddenException;

@ApplicationScoped
public class FakeAuthorizer implements Authorizer {

  @Override
  public void authorize(User user) {
    if (!user.roles().contains("jobs")) {
      throw new ForbiddenException("missing role jobs");
    }
  }
}
