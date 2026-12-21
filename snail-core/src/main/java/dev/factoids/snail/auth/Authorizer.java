package dev.factoids.snail.auth;

public interface Authorizer {

  void authorize(User user);
}
