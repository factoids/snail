package dev.factoids.snail.db.migrations;

import dev.factoids.snail.config.SnailConfig;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.Dependent;
import jakarta.enterprise.context.Initialized;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.interceptor.Interceptor;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.invoke.MethodHandles;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;
import org.eclipse.microprofile.config.inject.ConfigProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Dependent
public final class SchemaMigrator {

  private static final Logger logger =
      LoggerFactory.getLogger(MethodHandles.lookup().lookupClass());
  private static final long LOCK_ID = 5344309777289189066L;

  private final DataSource dataSource;
  private final List<String> migrations;

  @Inject
  public SchemaMigrator(DataSource dataSource) {
    this(dataSource, readMigrations());
  }

  SchemaMigrator(DataSource dataSource, List<String> migrations) {
    this.dataSource = dataSource;
    this.migrations = List.copyOf(migrations);
  }

  void migrateOnStartup(
      @Observes @Priority(Interceptor.Priority.PLATFORM_AFTER) @Initialized(ApplicationScoped.class) Object event,
      @ConfigProperties SnailConfig config)
      throws SQLException {
    if (config.dbMigrate()) {
      List<Integer> applied = migrate();
      if (!applied.isEmpty()) {
        logger.info("applied db migrations {}", applied);
      }
    }
  }

  public List<Integer> migrate() throws SQLException {
    try (Connection connection = dataSource.getConnection()) {
      connection.setNetworkTimeout(Runnable::run, 0);
      connection.setAutoCommit(false);
      try {
        List<Integer> applied = migrate(connection);
        connection.commit();
        return applied;
      } catch (Exception e) {
        try {
          connection.rollback();
        } catch (SQLException rollbackFailure) {
          e.addSuppressed(rollbackFailure);
        }
        throw e;
      }
    }
  }

  private List<Integer> migrate(Connection connection) throws SQLException {
    try (Statement statement = connection.createStatement()) {
      statement.execute("set local lock_timeout = '10min'");
      lock(connection);
      statement.execute("set local lock_timeout to default");
      statement.execute("""
create table if not exists schema_versions (
version int primary key,
executed_at timestamptz not null default now()
)
""");
      List<Integer> applied = new ArrayList<>();
      for (int version = currentVersion(statement) + 1; version <= migrations.size(); version++) {
        apply(connection, statement, version, migrations.get(version - 1));
        applied.add(version);
      }
      return List.copyOf(applied);
    }
  }

  private static void lock(Connection connection) throws SQLException {
    try (PreparedStatement lock = connection.prepareStatement("select pg_advisory_xact_lock(?)")) {
      lock.setLong(1, LOCK_ID);
      lock.execute();
    }
  }

  private static int currentVersion(Statement statement) throws SQLException {
    try (ResultSet rs = statement.executeQuery("select coalesce(max(version), 0) from schema_versions")) {
      rs.next();
      return rs.getInt(1);
    }
  }

  private static void apply(Connection connection, Statement statement, int version, String sql) throws SQLException {
    try {
      statement.execute(sql);
    } catch (SQLException e) {
      throw new SQLException(
          "migration %d failed: %s".formatted(version, e.getMessage()), e.getSQLState(), e.getErrorCode(), e);
    }
    try (PreparedStatement track = connection.prepareStatement("insert into schema_versions(version) values (?)")) {
      track.setInt(1, version);
      track.executeUpdate();
    }
  }

  private static List<String> readMigrations() {
    List<String> migrations = new ArrayList<>();
    for (int version = 1; ; version++) {
      try (InputStream in = SchemaMigrator.class.getResourceAsStream(version + ".sql")) {
        if (in == null) {
          return List.copyOf(migrations);
        }
        migrations.add(new String(in.readAllBytes(), StandardCharsets.UTF_8));
      } catch (IOException e) {
        throw new UncheckedIOException("cannot read migration " + version, e);
      }
    }
  }
}
