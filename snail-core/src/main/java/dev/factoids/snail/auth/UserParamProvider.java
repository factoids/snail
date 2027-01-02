package dev.factoids.snail.auth;

import java.util.function.Function;
import org.glassfish.jersey.server.ContainerRequest;
import org.glassfish.jersey.server.model.Parameter;
import org.glassfish.jersey.server.spi.internal.ValueParamProvider;
import org.jspecify.annotations.Nullable;
import org.slf4j.MDC;

final class UserParamProvider implements ValueParamProvider {

  private final UserResolver resolver;

  UserParamProvider(UserResolver resolver) {
    this.resolver = resolver;
  }

  @Override
  public @Nullable Function<ContainerRequest, ?> getValueProvider(Parameter parameter) {
    if (parameter.getSource() == Parameter.Source.CONTEXT && parameter.getRawType() == User.class) {
      return request -> {
        User user = resolver.resolve(request.getSecurityContext().getUserPrincipal());
        MDC.put("user_id", user.id());
        return user;
      };
    }
    return null;
  }

  @Override
  public PriorityType getPriority() {
    return Priority.HIGH;
  }
}
