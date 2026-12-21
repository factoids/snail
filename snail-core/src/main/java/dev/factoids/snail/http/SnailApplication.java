package dev.factoids.snail.http;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.core.Application;
import org.eclipse.microprofile.auth.LoginConfig;

@ApplicationScoped
@LoginConfig(authMethod = "MP-JWT")
public class SnailApplication extends Application {}
