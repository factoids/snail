package dev.factoids.snail.db;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.util.PropertyElf;
import dev.factoids.snail.config.SnailConfig;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.Dependent;
import jakarta.enterprise.inject.Disposes;
import jakarta.enterprise.inject.Produces;
import java.util.Properties;
import javax.sql.DataSource;
import org.eclipse.microprofile.config.Config;
import org.eclipse.microprofile.config.inject.ConfigProperties;

@Dependent
public class DataSourceProducer {

  private static final String HIKARI = "snail.db.hikari.";
  private static final String DRIVER = "snail.db.driver.";

  @Produces
  @ApplicationScoped
  public DataSource dataSource(@ConfigProperties SnailConfig config, Config mpConfig) {
    HikariConfig hikari = new HikariConfig();
    hikari.setPoolName(config.appName());
    hikari.setJdbcUrl(config.dbUrl());
    hikari.setUsername(config.dbUser());
    hikari.setPassword(config.dbPassword());
    hikari.setMaximumPoolSize(config.dbPoolSize());
    hikari.setConnectionTimeout(config.dbConnectionTimeout().toMillis());
    hikari.setValidationTimeout(config.dbValidationTimeout().toMillis());
    hikari.addDataSourceProperty("ApplicationName", config.appName());
    hikari.addDataSourceProperty(
        "socketTimeout", Long.toString(config.dbSocketTimeout().toSeconds()));
    hikari.addDataSourceProperty("tcpKeepAlive", Boolean.toString(config.dbTcpKeepAlive()));
    if (config.dbSsl()) {
      hikari.addDataSourceProperty("sslmode", "verify-full");
      hikari.addDataSourceProperty("sslfactory", "org.postgresql.ssl.DefaultJavaSSLFactory");
    }
    passThrough(hikari, mpConfig);
    return new HikariDataSource(hikari);
  }

  public void closeDataSource(@Disposes DataSource dataSource) {
    if (dataSource instanceof HikariDataSource hikari) {
      hikari.close();
    }
  }

  private static void passThrough(HikariConfig hikari, Config mpConfig) {
    Properties properties = new Properties();
    for (String name : mpConfig.getPropertyNames()) {
      if (name.startsWith(HIKARI)) {
        mpConfig.getOptionalValue(name, String.class)
            .ifPresent(value -> properties.setProperty(name.substring(HIKARI.length()), value));
      } else if (name.startsWith(DRIVER)) {
        mpConfig.getOptionalValue(name, String.class)
            .ifPresent(value -> hikari.addDataSourceProperty(name.substring(DRIVER.length()), value));
      }
    }
    PropertyElf.setTargetFromProperties(hikari, properties);
  }
}
