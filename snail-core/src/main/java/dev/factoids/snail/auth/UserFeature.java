package dev.factoids.snail.auth;

import jakarta.enterprise.context.Dependent;
import jakarta.enterprise.inject.spi.CDI;
import jakarta.ws.rs.core.Feature;
import jakarta.ws.rs.core.FeatureContext;
import jakarta.ws.rs.ext.Provider;
import org.glassfish.jersey.internal.inject.AbstractBinder;
import org.glassfish.jersey.server.spi.internal.ValueParamProvider;

@Provider
@Dependent
public final class UserFeature implements Feature {

  @Override
  public boolean configure(FeatureContext context) {
    UserParamProvider provider =
        new UserParamProvider(CDI.current().select(UserResolver.class).get());
    context.register(new AbstractBinder() {
      @Override
      protected void configure() {
        bind(provider).to(ValueParamProvider.class);
      }
    });
    return true;
  }
}
