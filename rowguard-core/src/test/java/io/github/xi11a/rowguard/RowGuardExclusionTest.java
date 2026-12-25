package io.github.xi11a.rowguard;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.xi11a.rowguard.mapping.ExtractionResult;
import io.github.xi11a.rowguard.mapping.MappingExtractor;
import io.github.xi11a.rowguard.model.ColumnMapping;
import io.github.xi11a.rowguard.model.EntityMapping;
import io.github.xi11a.rowguard.model.InheritanceKind;
import io.github.xi11a.rowguard.model.JavaKind;
import io.github.xi11a.rowguard.model.JsonShape;
import io.github.xi11a.rowguard.model.ScanResult;
import java.io.PrintWriter;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import java.util.logging.Logger;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;

class RowGuardExclusionTest {

  @Test
  void excludeColumnFiltersMatchingColumnGlobsBeforeRuleExecution() {
    ColumnMapping keepCol =
        new ColumnMapping(
            "code",
            "code",
            JavaKind.STRING,
            String.class.getName(),
            false,
            false,
            null,
            false,
            null,
            false,
            false,
            JsonShape.NONE,
            null);
    ColumnMapping excludedByEntityCol =
        new ColumnMapping(
            "legacyNotes",
            "legacy_notes",
            JavaKind.STRING,
            String.class.getName(),
            false,
            false,
            null,
            false,
            null,
            false,
            false,
            JsonShape.NONE,
            null);
    ColumnMapping excludedByAttr =
        new ColumnMapping(
            "address.zipCode",
            "zip",
            JavaKind.STRING,
            String.class.getName(),
            false,
            false,
            null,
            false,
            null,
            false,
            false,
            JsonShape.NONE,
            null);

    EntityMapping entity =
        new EntityMapping(
            "Employee",
            "com.example.Employee",
            "public",
            "employees",
            List.of("id"),
            InheritanceKind.NONE,
            List.of(keepCol, excludedByEntityCol, excludedByAttr));

    MappingExtractor stubExtractor =
        (classes, options) -> new ExtractionResult(List.of(entity), List.of());

    ScanResult result =
        RowGuard.builder()
            .entityClasses(List.of(RowGuardExclusionTest.class))
            .dataSource(stubDataSource())
            .mappingExtractor(stubExtractor)
            .excludeColumn("employees.legacy_*")
            .excludeColumn("Employee.address.*")
            .build()
            .scan();

    assertThat(result.meta().entitiesScanned()).isEqualTo(1);
    assertThat(result.meta().columnsScanned()).isEqualTo(1);
    assertThat(result.findings()).isEmpty();
  }

  private static DataSource stubDataSource() {
    DatabaseMetaData dbMeta =
        (DatabaseMetaData)
            Proxy.newProxyInstance(
                RowGuardExclusionTest.class.getClassLoader(),
                new Class<?>[] {DatabaseMetaData.class},
                (proxy, method, args) ->
                    switch (method.getName()) {
                      case "getDatabaseProductName" -> "PostgreSQL";
                      case "getDatabaseProductVersion" -> "16.0";
                      default -> null;
                    });

    Connection conn =
        (Connection)
            Proxy.newProxyInstance(
                RowGuardExclusionTest.class.getClassLoader(),
                new Class<?>[] {Connection.class},
                (proxy, method, args) ->
                    switch (method.getName()) {
                      case "getMetaData" -> dbMeta;
                      case "createStatement" ->
                          Proxy.newProxyInstance(
                              RowGuardExclusionTest.class.getClassLoader(),
                              new Class<?>[] {Statement.class},
                              (sProxy, sMethod, sArgs) -> false);
                      case "prepareStatement" -> {
                        String sql = (String) args[0];
                        yield stubPreparedStatement(sql);
                      }
                      default -> null;
                    });

    return new DataSource() {
      @Override
      public Connection getConnection() {
        return conn;
      }

      @Override
      public Connection getConnection(String username, String password) {
        return conn;
      }

      @Override
      public PrintWriter getLogWriter() {
        return null;
      }

      @Override
      public void setLogWriter(PrintWriter out) {}

      @Override
      public void setLoginTimeout(int seconds) {}

      @Override
      public int getLoginTimeout() {
        return 0;
      }

      @Override
      public Logger getParentLogger() {
        return Logger.getGlobal();
      }

      @Override
      public <T> T unwrap(Class<T> iface) {
        throw new UnsupportedOperationException();
      }

      @Override
      public boolean isWrapperFor(Class<?> iface) {
        return false;
      }
    };
  }

  private static PreparedStatement stubPreparedStatement(String sql) {
    boolean isInfoSchema = sql.contains("information_schema.columns");
    return (PreparedStatement)
        Proxy.newProxyInstance(
            RowGuardExclusionTest.class.getClassLoader(),
            new Class<?>[] {PreparedStatement.class},
            (proxy, method, args) -> {
              if ("executeQuery".equals(method.getName())) {
                return stubResultSet(isInfoSchema);
              }
              return null;
            });
  }

  private static ResultSet stubResultSet(boolean isInfoSchema) {
    final int[] index = {-1};
    String[][] infoRows = {
      {"id", "bigint", "int8"},
      {"code", "character varying", "varchar"},
      {"legacy_notes", "text", "text"},
      {"zip", "character varying", "varchar"}
    };
    return (ResultSet)
        Proxy.newProxyInstance(
            RowGuardExclusionTest.class.getClassLoader(),
            new Class<?>[] {ResultSet.class},
            (proxy, method, args) ->
                switch (method.getName()) {
                  case "next" -> {
                    index[0]++;
                    yield isInfoSchema ? index[0] < infoRows.length : index[0] == 0;
                  }
                  case "getString" -> {
                    String col = (String) args[0];
                    int row = index[0];
                    yield switch (col) {
                      case "column_name" -> infoRows[row][0];
                      case "data_type" -> infoRows[row][1];
                      case "udt_name" -> infoRows[row][2];
                      default -> null;
                    };
                  }
                  case "getLong" -> 0L;
                  default -> null;
                });
  }
}
