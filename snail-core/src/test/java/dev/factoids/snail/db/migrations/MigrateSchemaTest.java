package dev.factoids.snail.db.migrations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.factoids.snail.db.FakeDatabase;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;

class MigrateSchemaTest {

  private static final String CREATE_LETTERS = "create table letters (id int primary key)";
  private static final String INSERT_LETTER = "insert into letters values (1)";

  private final FakeDatabase database = new FakeDatabase();
  private final DataSource dataSource = database.dataSource(Map.of());

  @Test
  void happyPath() throws SQLException {
    List<Integer> applied = migrator(CREATE_LETTERS, INSERT_LETTER).migrate();

    assertThat(applied).containsExactly(1, 2);
    assertThat(query("select count(*) from letters")).containsExactly(1);
    assertThat(query("select version from schema_versions order by version"))
        .containsExactly(1, 2);
  }

  @Test
  void applyOnlyNewMigrations() throws SQLException {
    migrator(CREATE_LETTERS).migrate();

    assertThat(migrator(CREATE_LETTERS, INSERT_LETTER).migrate()).containsExactly(2);
  }

  @Test
  void doNothingWhenSchemaIsUpToDate() throws SQLException {
    migrator(CREATE_LETTERS, INSERT_LETTER).migrate();

    assertThat(migrator(CREATE_LETTERS, INSERT_LETTER).migrate()).isEmpty();
  }

  @Test
  void rollBackEverythingWhenMigrationFails() throws SQLException {
    assertThatThrownBy(() -> migrator(CREATE_LETTERS, "boom").migrate())
        .isInstanceOf(SQLException.class)
        .hasMessageStartingWith("migration 2 failed");

    assertThat(query("select count(*) from pg_tables where schemaname = 'public'"))
        .containsExactly(0);
  }

  @Test
  void applyOnceWhenInstancesStartTogether() throws SQLException, InterruptedException, ExecutionException {
    SchemaMigrator migrator = migrator("select pg_sleep(0.5); " + CREATE_LETTERS + "; " + INSERT_LETTER);
    List<Integer> applied = new ArrayList<>();
    try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
      Future<List<Integer>> first = executor.submit(migrator::migrate);
      Future<List<Integer>> second = executor.submit(migrator::migrate);
      applied.addAll(first.get());
      applied.addAll(second.get());
    }

    assertThat(applied).containsExactly(1);
    assertThat(query("select count(*) from letters")).containsExactly(1);
  }

  @Test
  void allowMigrationSlowerThanSocketTimeout() throws SQLException {
    DataSource impatient = database.dataSource(Map.of("socketTimeout", "1"));

    assertThat(new SchemaMigrator(impatient, List.of("select pg_sleep(1.5); " + CREATE_LETTERS)).migrate())
        .containsExactly(1);
  }

  private SchemaMigrator migrator(String... migrations) {
    return new SchemaMigrator(dataSource, List.of(migrations));
  }

  private List<Integer> query(String sql) throws SQLException {
    try (Connection connection = dataSource.getConnection();
        Statement statement = connection.createStatement();
        ResultSet rs = statement.executeQuery(sql)) {
      List<Integer> values = new ArrayList<>();
      while (rs.next()) {
        values.add(rs.getInt(1));
      }
      return values;
    }
  }
}
