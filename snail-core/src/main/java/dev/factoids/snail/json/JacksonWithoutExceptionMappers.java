package dev.factoids.snail.json;

import jakarta.annotation.Priority;
import jakarta.ws.rs.core.FeatureContext;
import org.glassfish.jersey.internal.spi.AutoDiscoverable;
import org.glassfish.jersey.jackson.JacksonFeature;

@Priority(AutoDiscoverable.DEFAULT_PRIORITY - 1)
public final class JacksonWithoutExceptionMappers implements AutoDiscoverable {

  @Override
  public void configure(FeatureContext context) {
    if (!context.getConfiguration().isRegistered(JacksonFeature.class)) {
      context.register(JacksonFeature.withoutExceptionMappers());
    }
  }
}
