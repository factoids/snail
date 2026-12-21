package dev.factoids.snail.db.migrations;

import static org.assertj.core.api.Assertions.assertThat;

import dev.factoids.snail.db.FakeDatabase;
import io.helidon.microprofile.testing.AddBean;
import io.helidon.microprofile.testing.AddConfigSource;
import io.helidon.microprofile.testing.junit5.HelidonTest;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.Initialized;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.interceptor.Interceptor;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.sql.DataSource;
import org.eclipse.microprofile.config.spi.ConfigSource;
import org.junit.jupiter.api.Test;

@HelidonTest
@AddBean(MigrateOnStartupTest.BeforeServerStart.class)
class MigrateOnStartupTest {

  @Inject
  DataSource dataSource;

  @AddConfigSource
  static ConfigSource database() {
    return new FakeDatabase();
  }

  @Test
  void happyPath() throws SQLException {
    assertThat(BeforeServerStart.versionTableExisted).isTrue();
    assertThat(versionTableExists(dataSource)).isTrue();
  }

  @Test
  void keepSocketTimeoutAfterMigration() throws SQLException {
    try (Connection connection = dataSource.getConnection()) {
      assertThat(connection.getNetworkTimeout()).isEqualTo(10_000);
    }
  }

  private static boolean versionTableExists(DataSource dataSource) throws SQLException {
    try (Connection connection = dataSource.getConnection();
        Statement statement = connection.createStatement();
        ResultSet rs = statement.executeQuery("select to_regclass('schema_versions') is not null")) {
      rs.next();
      return rs.getBoolean(1);
    }
  }

  public static class BeforeServerStart {
    static final AtomicBoolean versionTableExisted = new AtomicBoolean();

    void check(
        @Observes @Priority(Interceptor.Priority.PLATFORM_AFTER + 50) @Initialized(ApplicationScoped.class)
            Object event,
        DataSource dataSource)
        throws SQLException {
      versionTableExisted.set(versionTableExists(dataSource));
    }
  }
}
