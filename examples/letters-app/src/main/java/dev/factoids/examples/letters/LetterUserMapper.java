package dev.factoids.examples.letters;

import com.fasterxml.jackson.databind.JsonNode;
import dev.factoids.snail.auth.User;
import dev.factoids.snail.auth.UserMapper;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.HashSet;
import java.util.Set;

@ApplicationScoped
public class LetterUserMapper implements UserMapper {

  @Override
  public User map(JsonNode claims) {
    Set<String> roles = new HashSet<>();
    claims.path("roles").forEach(role -> roles.add(role.asText()));
    return new User(claims.path("sub").asText(), roles);
  }
}
