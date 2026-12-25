package io.github.xi11a.rowguard.dialect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.xi11a.rowguard.model.ColumnMapping;
import io.github.xi11a.rowguard.model.EnumMapping;
import io.github.xi11a.rowguard.model.EnumStyle;
import io.github.xi11a.rowguard.model.ForeignKeyTarget;
import io.github.xi11a.rowguard.model.JavaKind;
import io.github.xi11a.rowguard.model.JsonShape;
import io.github.xi11a.rowguard.rule.Probe;
import io.github.xi11a.rowguard.rule.RuleContext;
import io.github.xi11a.rowguard.rule.StringExceedsLengthRule;
import io.github.xi11a.rowguard.sql.SchemaIntrospector.ColumnMetadata;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class DialectTest {

  @Test
  void registryResolvesPostgresMySqlMariaDbAndRejectsUnknownDialects() throws SQLException {
    assertThat(DialectRegistry.forDatabaseProductName("PostgreSQL"))
        .isSameAs(PostgresDialect.INSTANCE);
    assertThat(DialectRegistry.forDatabaseProductName("MySQL")).isSameAs(MySqlDialect.INSTANCE);
    assertThat(DialectRegistry.forDatabaseProductName("MariaDB")).isSameAs(MariaDbDialect.INSTANCE);
    assertThat(DialectRegistry.forDatabaseProductName(null)).isSameAs(PostgresDialect.INSTANCE);

    assertThat(DialectRegistry.forJdbcUrl("jdbc:postgresql://localhost:5432/app"))
        .isSameAs(PostgresDialect.INSTANCE);
    assertThat(DialectRegistry.forJdbcUrl("jdbc:mysql://localhost:3306/app"))
        .isSameAs(MySqlDialect.INSTANCE);
    assertThat(DialectRegistry.forJdbcUrl("jdbc:mariadb://localhost:3306/app"))
        .isSameAs(MariaDbDialect.INSTANCE);

    assertThat(DialectRegistry.forId(DialectId.POSTGRESQL)).isSameAs(PostgresDialect.INSTANCE);
    assertThat(DialectRegistry.forId(DialectId.MYSQL)).isSameAs(MySqlDialect.INSTANCE);
    assertThat(DialectRegistry.forId(DialectId.MARIADB)).isSameAs(MariaDbDialect.INSTANCE);

    assertThatThrownBy(() -> DialectRegistry.forJdbcUrl("jdbc:oracle:thin:@localhost:1521:xe"))
        .isInstanceOf(UnsupportedOperationException.class);
    assertThatThrownBy(() -> DialectRegistry.forDatabaseProductName("Oracle"))
        .isInstanceOf(UnsupportedOperationException.class);

    assertThat(DialectRegistry.forConnection(proxyConnectionWithProduct("PostgreSQL")))
        .isSameAs(PostgresDialect.INSTANCE);
    assertThat(DialectRegistry.forConnection(proxyConnectionWithProduct("MySQL")))
        .isSameAs(MySqlDialect.INSTANCE);
    assertThat(DialectRegistry.forConnection(proxyConnectionWithProduct("MariaDB")))
        .isSameAs(MariaDbDialect.INSTANCE);
  }

  @Test
  void mySqlAndMariaDbDialectsQuoteAndBuildPredicates() {
    for (DbDialect d : List.of(MySqlDialect.INSTANCE, MariaDbDialect.INSTANCE)) {
      assertThat(d.quoteIdentifier("emp`name")).isEqualTo("`emp``name`");
      assertThat(d.qualifiedTable("app_db", "employees")).isEqualTo("`app_db`.`employees`");
      assertThat(d.informationSchemaColumnsQuery()).contains("COLUMN_TYPE AS udt_name");
      assertThat(d.isNumericType(new ColumnMetadata("cnt", "bigint", "bigint"))).isTrue();
      assertThat(d.isTextType(new ColumnMetadata("code", "varchar", "varchar(32)"))).isTrue();
      assertThat(d.isTemporalWatermarkType(new ColumnMetadata("ts", "datetime", "datetime")))
          .isTrue();

      SqlFragment enumPred =
          d.unknownEnumStringPredicate(
              "`status`",
              null,
              new EnumMapping(EnumStyle.STRING, List.of("ACTIVE", "INACTIVE"), false));
      assertThat(enumPred.sql()).contains("COLLATE utf8mb4_bin NOT IN (?, ?)");
      assertThat(enumPred.params()).hasSize(2);

      SqlFragment uuidPred = d.invalidUuidPredicate("`ext_id`", "ignored");
      assertThat(uuidPred.sql())
          .isEqualTo("`ext_id` IS NOT NULL AND NOT (CAST(`ext_id` AS CHAR) REGEXP ?)");

      SqlFragment jsonPred = d.invalidJsonShapePredicate("`payload`", JsonShape.ARRAY);
      assertThat(jsonPred.sql())
          .contains("JSON_VALID(`payload`) = 1")
          .contains("JSON_TYPE(`payload`) <> ?");
    }
    assertThat(MySqlDialect.INSTANCE.hibernateDialectClassName())
        .isEqualTo("org.hibernate.dialect.MySQLDialect");
    assertThat(MariaDbDialect.INSTANCE.hibernateDialectClassName())
        .isEqualTo("org.hibernate.dialect.MariaDBDialect");
  }

  @Test
  void postgresDialectQuotesIdentifiersAndRejectsInvalidOnes() {
    assertThat(PostgresDialect.INSTANCE.quoteIdentifier("emp\"name")).isEqualTo("\"emp\"\"name\"");
    assertThat(PostgresDialect.INSTANCE.qualifiedTable("public", "employees"))
        .isEqualTo("\"public\".\"employees\"");
    assertThatThrownBy(() -> PostgresDialect.INSTANCE.quoteIdentifier(" "))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> PostgresDialect.INSTANCE.quoteIdentifier("bad\0id"))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void postgresDialectIdentifiesColumnTypesAndBuildsExpectedPredicates() {
    PostgresDialect pg = PostgresDialect.INSTANCE;

    assertThat(pg.isNumericType(new ColumnMetadata("age", "integer", "int4"))).isTrue();
    assertThat(pg.isNumericType(new ColumnMetadata("name", "character varying", "varchar")))
        .isFalse();
    assertThat(pg.isTextType(new ColumnMetadata("name", "character varying", "varchar"))).isTrue();
    assertThat(pg.isUuidType(new ColumnMetadata("id", "uuid", "uuid"))).isTrue();
    assertThat(pg.isUserDefinedEnumType(new ColumnMetadata("status", "USER-DEFINED", "emp_status")))
        .isTrue();
    assertThat(
            pg.isTemporalWatermarkType(
                new ColumnMetadata("updated_at", "timestamp with time zone", "timestamptz")))
        .isTrue();

    SqlFragment enumPred =
        pg.unknownEnumStringPredicate(
            "\"status\"",
            null,
            new EnumMapping(EnumStyle.STRING, List.of("ACTIVE", "INACTIVE"), false));
    assertThat(enumPred.sql()).isEqualTo("\"status\" IS NOT NULL AND \"status\"::text <> ALL (?)");
    assertThat(enumPred.params()).hasSize(1);

    SqlFragment lenPred = pg.stringExceedsLengthPredicate("\"code\"", 10);
    assertThat(lenPred.sql()).isEqualTo("char_length(\"code\") > ?");

    SqlFragment numPred =
        pg.numericOverflowPredicate("\"score\"", BigDecimal.ZERO, BigDecimal.valueOf(100));
    assertThat(numPred.sql())
        .isEqualTo("\"score\" IS NOT NULL AND (\"score\" < ? OR \"score\" > ?)");

    SqlFragment jsonPred = pg.invalidJsonShapePredicate("\"payload\"", JsonShape.OBJECT);
    assertThat(jsonPred.sql())
        .contains("pg_input_is_valid(\"payload\"::text, ?)")
        .contains("jsonb_typeof(\"payload\"::jsonb)");

    SqlFragment wmPred = pg.watermarkPredicate("\"public\".\"emp\".\"updated_at\"", Instant.EPOCH);
    assertThat(wmPred.sql()).isEqualTo("\"public\".\"emp\".\"updated_at\" >= ?");
    assertThat(wmPred.params()).hasSize(1);
  }

  @Test
  void postgresDialectChecksForeignKeyAndTemporalCompatibility() {
    PostgresDialect pg = PostgresDialect.INSTANCE;
    ColumnMapping fkCol =
        new ColumnMapping(
            "deptId",
            "dept_id",
            JavaKind.WRAPPER,
            Integer.class.getName(),
            false,
            true,
            null,
            false,
            null,
            false,
            false,
            JsonShape.NONE,
            new ForeignKeyTarget("Department", "", "departments", "id"));

    assertThat(
            pg.checkForeignKeyCompatibility(
                fkCol,
                new ColumnMetadata("dept_id", "integer", "int4"),
                new ColumnMetadata("id", "bigint", "int8")))
        .isNull();
    assertThat(
            pg.checkForeignKeyCompatibility(
                fkCol,
                new ColumnMetadata("dept_id", "integer", "int4"),
                new ColumnMetadata("id", "uuid", "uuid")))
        .contains("not type-compatible");

    ColumnMapping temporalCol =
        new ColumnMapping(
            "hiredOn",
            "hired_on",
            JavaKind.OTHER,
            "java.time.LocalDate",
            false,
            true,
            null,
            false,
            null,
            false,
            false,
            JsonShape.NONE,
            null);
    assertThat(
            pg.checkTemporalCompatibility(
                temporalCol, new ColumnMetadata("hired_on", "integer", "int4")))
        .contains("numeric database type");
    assertThat(
            pg.checkTemporalCompatibility(
                temporalCol, new ColumnMetadata("hired_on", "text", "text")))
        .isNull();
  }

  @Test
  void probeRespectsCustomDbDialectQuotingAndWatermark() {
    DbDialect customDialect = new BacktickStubDialect();
    ColumnMapping col =
        new ColumnMapping(
            "code",
            "code",
            JavaKind.STRING,
            String.class.getName(),
            false,
            true,
            8,
            true,
            null,
            false,
            false,
            JsonShape.NONE,
            null);
    var entity =
        new io.github.xi11a.rowguard.model.EntityMapping(
            "Item",
            "com.example.Item",
            "app_db",
            "items",
            List.of("id"),
            io.github.xi11a.rowguard.model.InheritanceKind.NONE,
            List.of(col));

    Probe probe =
        new StringExceedsLengthRule()
            .buildProbe(
                entity,
                col,
                "app_db",
                "items",
                "code",
                new RuleContext(false, 10, false, customDialect));
    assertThat(probe.countSql())
        .isEqualTo("SELECT COUNT(*) FROM `app_db`.`items` WHERE CHAR_LENGTH(`code`) > ?");
    assertThat(probe.sampleSql())
        .isEqualTo(
            "SELECT `id`, LEFT(`code`, 80) AS observed_value FROM `app_db`.`items` "
                + "WHERE CHAR_LENGTH(`code`) > ? ORDER BY `id` LIMIT ?");

    Probe filtered =
        probe.withWatermark(customDialect, "app_db", "items", "updated_at", Instant.EPOCH);
    assertThat(filtered.countSql())
        .isEqualTo(
            "SELECT COUNT(*) FROM `app_db`.`items` "
                + "WHERE (CHAR_LENGTH(`code`) > ?) AND `app_db`.`items`.`updated_at` >= ?");
  }

  private static Connection proxyConnectionWithProduct(String product) {
    DatabaseMetaData meta =
        (DatabaseMetaData)
            Proxy.newProxyInstance(
                DialectTest.class.getClassLoader(),
                new Class<?>[] {DatabaseMetaData.class},
                (proxy, method, args) -> {
                  if ("getDatabaseProductName".equals(method.getName())) {
                    return product;
                  }
                  return null;
                });
    return (Connection)
        Proxy.newProxyInstance(
            DialectTest.class.getClassLoader(),
            new Class<?>[] {Connection.class},
            (proxy, method, args) -> {
              if ("getMetaData".equals(method.getName())) {
                return meta;
              }
              return null;
            });
  }

  private static final class BacktickStubDialect implements DbDialect {
    @Override
    public DialectId id() {
      return DialectId.MYSQL;
    }

    @Override
    public String displayName() {
      return "MySQL";
    }

    @Override
    public String hibernateDialectClassName() {
      return "org.hibernate.dialect.MySQLDialect";
    }

    @Override
    public String defaultSchema(Connection connection, String configuredSchema) {
      return configuredSchema;
    }

    @Override
    public String quoteIdentifier(String identifier) {
      return "`" + identifier.replace("`", "``") + "`";
    }

    @Override
    public void configureReadOnlySession(Connection connection, int statementTimeoutSeconds) {}

    @Override
    public String informationSchemaColumnsQuery() {
      return PostgresDialect.INSTANCE.informationSchemaColumnsQuery();
    }

    @Override
    public boolean isNumericType(ColumnMetadata col) {
      return PostgresDialect.INSTANCE.isNumericType(col);
    }

    @Override
    public boolean isUserDefinedEnumType(ColumnMetadata col) {
      return false;
    }

    @Override
    public boolean isTemporalWatermarkType(ColumnMetadata col) {
      return PostgresDialect.INSTANCE.isTemporalWatermarkType(col);
    }

    @Override
    public boolean isTextType(ColumnMetadata col) {
      return PostgresDialect.INSTANCE.isTextType(col);
    }

    @Override
    public boolean isUuidType(ColumnMetadata col) {
      return false;
    }

    @Override
    public String castAsTextExpr(String quotedColumn) {
      return "CAST(" + quotedColumn + " AS CHAR)";
    }

    @Override
    public String stringPreviewExpr(String quotedColumn, int maxChars) {
      return "LEFT(" + quotedColumn + ", " + maxChars + ")";
    }

    @Override
    public SqlFragment unknownEnumStringPredicate(
        String quotedCol, ColumnMetadata dbCol, EnumMapping enumMapping) {
      return PostgresDialect.INSTANCE.unknownEnumStringPredicate(quotedCol, dbCol, enumMapping);
    }

    @Override
    public SqlFragment enumOrdinalOutOfRangePredicate(String quotedCol, int constantCount) {
      return PostgresDialect.INSTANCE.enumOrdinalOutOfRangePredicate(quotedCol, constantCount);
    }

    @Override
    public SqlFragment stringExceedsLengthPredicate(String quotedCol, int maxLength) {
      return new SqlFragment(
          "CHAR_LENGTH(" + quotedCol + ") > ?",
          List.of(io.github.xi11a.rowguard.rule.SqlParam.ofInt(maxLength)));
    }

    @Override
    public SqlFragment numericOverflowPredicate(String quotedCol, BigDecimal min, BigDecimal max) {
      return PostgresDialect.INSTANCE.numericOverflowPredicate(quotedCol, min, max);
    }

    @Override
    public SqlFragment invalidUuidPredicate(String quotedCol, String canonicalUuidRegex) {
      return PostgresDialect.INSTANCE.invalidUuidPredicate(quotedCol, canonicalUuidRegex);
    }

    @Override
    public String checkTemporalCompatibility(ColumnMapping column, ColumnMetadata dbCol) {
      return null;
    }

    @Override
    public SqlFragment invalidTemporalPredicate(String quotedCol, String javaType) {
      return PostgresDialect.INSTANCE.invalidTemporalPredicate(quotedCol, javaType);
    }

    @Override
    public String checkJsonCompatibility(ColumnMapping column, ColumnMetadata dbCol) {
      return null;
    }

    @Override
    public SqlFragment invalidJsonShapePredicate(String quotedCol, JsonShape shape) {
      return PostgresDialect.INSTANCE.invalidJsonShapePredicate(quotedCol, shape);
    }

    @Override
    public String checkForeignKeyCompatibility(
        ColumnMapping column, ColumnMetadata sourceCol, ColumnMetadata targetCol) {
      return null;
    }

    @Override
    public SqlFragment watermarkPredicate(String qualifiedCol, Instant changedSince) {
      return new SqlFragment(
          qualifiedCol + " >= ?",
          List.of(io.github.xi11a.rowguard.rule.SqlParam.ofTimestamp(changedSince)));
    }
  }
}
