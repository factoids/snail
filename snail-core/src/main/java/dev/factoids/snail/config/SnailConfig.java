package dev.factoids.snail.config;

import jakarta.enterprise.context.Dependent;
import java.time.Duration;
import org.eclipse.microprofile.config.inject.ConfigProperties;
import org.eclipse.microprofile.config.inject.ConfigProperty;

@Dependent
@ConfigProperties(prefix = "snail")
public final class SnailConfig {

  @ConfigProperty(name = "app.name")
  @SuppressWarnings("NullAway.Init")
  private String appName;

  @ConfigProperty(name = "parallelism")
  private int parallelism = 4;

  @ConfigProperty(name = "poll-interval")
  private Duration pollInterval = Duration.ofSeconds(2);

  @ConfigProperty(name = "job-timeout")
  private Duration jobTimeout = Duration.ofSeconds(30);

  @ConfigProperty(name = "max-attempts")
  private int maxAttempts = 5;

  @ConfigProperty(name = "db.url")
  private String dbUrl = "jdbc:postgresql://localhost:5432/app";

  @ConfigProperty(name = "db.user")
  @SuppressWarnings("NullAway.Init")
  private String dbUser;

  @ConfigProperty(name = "db.password")
  @SuppressWarnings("NullAway.Init")
  private String dbPassword;

  @ConfigProperty(name = "db.pool-size")
  private int dbPoolSize = 3;

  @ConfigProperty(name = "db.connection-timeout")
  private Duration dbConnectionTimeout = Duration.ofSeconds(1);

  @ConfigProperty(name = "db.validation-timeout")
  private Duration dbValidationTimeout = Duration.ofSeconds(2);

  @ConfigProperty(name = "db.socket-timeout")
  private Duration dbSocketTimeout = Duration.ofSeconds(10);

  @ConfigProperty(name = "db.tcp-keep-alive")
  private boolean dbTcpKeepAlive = true;

  @ConfigProperty(name = "db.ssl")
  private boolean dbSsl = false;

  @ConfigProperty(name = "db.migrate")
  private boolean dbMigrate = true;

  public String appName() {
    return appName;
  }

  public int parallelism() {
    return parallelism;
  }

  public Duration pollInterval() {
    return pollInterval;
  }

  public Duration jobTimeout() {
    return jobTimeout;
  }

  public int maxAttempts() {
    return maxAttempts;
  }

  public String dbUrl() {
    return dbUrl;
  }

  public String dbUser() {
    return dbUser;
  }

  public String dbPassword() {
    return dbPassword;
  }

  public int dbPoolSize() {
    return dbPoolSize;
  }

  public Duration dbConnectionTimeout() {
    return dbConnectionTimeout;
  }

  public Duration dbValidationTimeout() {
    return dbValidationTimeout;
  }

  public Duration dbSocketTimeout() {
    return dbSocketTimeout;
  }

  public boolean dbTcpKeepAlive() {
    return dbTcpKeepAlive;
  }

  public boolean dbSsl() {
    return dbSsl;
  }

  public boolean dbMigrate() {
    return dbMigrate;
  }
}
