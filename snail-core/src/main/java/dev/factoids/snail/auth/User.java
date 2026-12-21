package dev.factoids.snail.auth;

import java.util.Set;

public record User(String id, Set<String> roles) {

  public User {
    roles = Set.copyOf(roles);
  }
}
