package dev.factoids.snail.db;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.eclipse.microprofile.config.spi.ConfigSource;
import org.jspecify.annotations.Nullable;

public final class FakeDatabase implements ConfigSource {

  private static final EmbeddedPostgres POSTGRES = startPostgres();
  private static final AtomicInteger DATABASES = new AtomicInteger();

  private final String name = "letters_" + DATABASES.incrementAndGet();
  private final Map<String, String> properties;

  public FakeDatabase() {
    try (Connection connection = POSTGRES.getPostgresDatabase().getConnection();
        Statement statement = connection.createStatement()) {
      statement.execute("create database " + name);
    } catch (SQLException e) {
      throw new IllegalStateException(e);
    }
    properties = Map.of(
        "snail.db.url", "jdbc:postgresql://localhost:%d/%s".formatted(POSTGRES.getPort(), name),
        "snail.db.user", "postgres",
        "snail.db.password", "postgres",
        "snail.db.migrate", "true");
  }

  public DataSource dataSource(Map<String, String> driverProperties) {
    return POSTGRES.getDatabase("postgres", name, driverProperties);
  }

  @Override
  public Set<String> getPropertyNames() {
    return properties.keySet();
  }

  @Override
  public @Nullable String getValue(String propertyName) {
    return properties.get(propertyName);
  }

  @Override
  public String getName() {
    return "fake-database";
  }

  private static EmbeddedPostgres startPostgres() {
    try {
      return EmbeddedPostgres.start();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
