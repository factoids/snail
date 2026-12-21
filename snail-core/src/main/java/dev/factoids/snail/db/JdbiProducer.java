package dev.factoids.snail.db;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.factoids.snail.job.JobDao;
import dev.factoids.snail.util.IdempotencyKey;
import jakarta.enterprise.context.Dependent;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;
import java.lang.reflect.Type;
import java.sql.Types;
import java.util.Optional;
import javax.sql.DataSource;
import org.jdbi.v3.core.Jdbi;
import org.jdbi.v3.core.argument.AbstractArgumentFactory;
import org.jdbi.v3.core.argument.Argument;
import org.jdbi.v3.core.config.ConfigRegistry;
import org.jdbi.v3.core.mapper.ColumnMappers;
import org.jdbi.v3.core.mapper.RowMapper;
import org.jdbi.v3.core.mapper.RowMapperFactory;
import org.jdbi.v3.core.mapper.reflect.ConstructorMapper;
import org.jdbi.v3.core.statement.SqlStatements;
import org.jdbi.v3.core.statement.StatementContext;
import org.jdbi.v3.core.statement.StatementException;
import org.jdbi.v3.core.statement.StatementExceptions;
import org.jdbi.v3.jackson2.Jackson2Config;
import org.jdbi.v3.jackson2.Jackson2Plugin;
import org.jdbi.v3.postgres.PostgresPlugin;
import org.jdbi.v3.sqlobject.SqlObjectPlugin;

@Dependent
public final class JdbiProducer {

  @Produces
  @Singleton
  Jdbi jdbi(DataSource dataSource, ObjectMapper mapper) {
    Jdbi jdbi = Jdbi.create(dataSource)
        .installPlugin(new SqlObjectPlugin())
        .installPlugin(new PostgresPlugin())
        .installPlugin(new Jackson2Plugin())
        .configure(Jackson2Config.class, config -> config.setMapper(mapper));
    jdbi.registerRowMapper(new RecordConstructorRowMapper());
    jdbi.registerArgument(new IdempotencyKeyArgumentFactory());
    jdbi.getConfig(ColumnMappers.class).setCoalesceNullPrimitivesToDefaults(false);
    jdbi.getConfig(SqlStatements.class).setAttachAllStatementsForCleanup(true);
    jdbi.getConfig(SqlStatements.class).setIncludeBindingsInTelemetry(false);
    jdbi.getConfig(StatementExceptions.class).setMessageRendering(JdbiProducer::withoutArguments);
    return jdbi;
  }

  @Produces
  @Singleton
  JobDao jobDao(Jdbi jdbi) {
    return jdbi.onDemand(JobDao.class);
  }

  private static String withoutArguments(StatementException exception) {
    StatementContext context = exception.getStatementContext();
    if (context == null) {
      return exception.getShortMessage();
    }
    return "%s [statement:\"%s\"]".formatted(exception.getShortMessage(), context.getRenderedSql());
  }

  public static final class RecordConstructorRowMapper implements RowMapperFactory {

    @Override
    public Optional<RowMapper<?>> build(Type type, ConfigRegistry config) {
      if (type instanceof Class<?> clazz && clazz.isRecord()) {
        return ConstructorMapper.factory(clazz).build(type, config);
      }
      return Optional.empty();
    }
  }

  static final class IdempotencyKeyArgumentFactory extends AbstractArgumentFactory<IdempotencyKey> {

    IdempotencyKeyArgumentFactory() {
      super(Types.VARCHAR);
    }

    @Override
    protected Argument build(IdempotencyKey key, ConfigRegistry config) {
      return (position, statement, _) -> statement.setString(position, key.value());
    }
  }
}
