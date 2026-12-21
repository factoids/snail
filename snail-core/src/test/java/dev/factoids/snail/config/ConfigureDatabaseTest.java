package dev.factoids.snail.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.zaxxer.hikari.HikariDataSource;
import dev.factoids.snail.db.DataSourceProducer;
import io.helidon.microprofile.testing.AddConfig;
import io.helidon.microprofile.testing.junit5.HelidonTest;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import javax.sql.DataSource;
import org.eclipse.microprofile.config.Config;
import org.eclipse.microprofile.config.inject.ConfigProperties;
import org.junit.jupiter.api.Test;

@HelidonTest
@AddConfig(key = "snail.db.connection-timeout", value = "PT0.3S")
@AddConfig(key = "snail.db.ssl", value = "true")
@AddConfig(key = "snail.db.hikari.initializationFailTimeout", value = "-1")
class ConfigureDatabaseTest {

  @Inject
  @ConfigProperties
  SnailConfig config;

  @Inject
  Config mpConfig;

  @Inject
  Instance<DataSource> dataSources;

  @Test
  void happyPath() {
    try (HikariDataSource pool = createPool()) {
      assertThat(pool.getPoolName()).isEqualTo("letters");
      assertThat(pool.getJdbcUrl()).isEqualTo("jdbc:postgresql://db.test:5432/letters");
      assertThat(pool.getUsername()).isEqualTo("letters");
      assertThat(pool.getPassword()).isEqualTo("secret");
      assertThat(pool.getConnectionTimeout()).isEqualTo(300);
      assertThat(pool.getDataSourceProperties())
          .containsEntry("ApplicationName", "letters")
          .containsEntry("sslmode", "verify-full")
          .containsEntry("sslfactory", "org.postgresql.ssl.DefaultJavaSSLFactory");
    }
  }

  @Test
  void useDefaultsForMissingOptions() {
    try (HikariDataSource pool = createPool()) {
      assertThat(pool.getMaximumPoolSize()).isEqualTo(3);
      assertThat(pool.getValidationTimeout()).isEqualTo(2000);
      assertThat(pool.getDataSourceProperties())
          .containsEntry("socketTimeout", "10")
          .containsEntry("tcpKeepAlive", "true");
    }
  }

  @Test
  @AddConfig(key = "snail.db.hikari.leakDetectionThreshold", value = "60000")
  @AddConfig(key = "snail.db.driver.connectTimeout", value = "5")
  @AddConfig(key = "snail.db.driver.sslmode", value = "verify-ca")
  void passOptionsToHikariAndDriver() {
    try (HikariDataSource pool = createPool()) {
      assertThat(pool.getInitializationFailTimeout()).isEqualTo(-1);
      assertThat(pool.getLeakDetectionThreshold()).isEqualTo(60000);
      assertThat(pool.getDataSourceProperties())
          .containsEntry("connectTimeout", "5")
          .containsEntry("sslmode", "verify-ca");
    }
  }

  @Test
  void createOneDataSource() {
    assertThat(dataSources.isResolvable()).isTrue();
  }

  private HikariDataSource createPool() {
    return (HikariDataSource) new DataSourceProducer().dataSource(config, mpConfig);
  }
}
