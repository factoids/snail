package dev.factoids.snail.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.NotAuthorizedException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.security.Principal;
import java.util.Base64;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.jspecify.annotations.Nullable;

@ApplicationScoped
public class UserResolver {

  private final ObjectMapper mapper;
  private final UserMapper userMapper;

  @Inject
  public UserResolver(ObjectMapper mapper, UserMapper userMapper) {
    this.mapper = mapper;
    this.userMapper = userMapper;
  }

  public User resolve(@Nullable Principal principal) {
    if (!(principal instanceof JsonWebToken token)) {
      throw new NotAuthorizedException("Bearer");
    }
    JsonNode result;
    String rawToken = token.getRawToken();
    String payload = rawToken.substring(rawToken.indexOf('.') + 1, rawToken.lastIndexOf('.'));
    try {
      result = mapper.readTree(Base64.getUrlDecoder().decode(payload));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return userMapper.map(result);
  }
}
