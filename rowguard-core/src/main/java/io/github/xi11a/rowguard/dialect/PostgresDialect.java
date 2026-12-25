package io.github.xi11a.rowguard.dialect;

import io.github.xi11a.rowguard.model.ColumnMapping;
import io.github.xi11a.rowguard.model.EnumMapping;
import io.github.xi11a.rowguard.model.ForeignKeyTarget;
import io.github.xi11a.rowguard.model.JsonShape;
import io.github.xi11a.rowguard.rule.SqlParam;
import io.github.xi11a.rowguard.sql.SchemaIntrospector.ColumnMetadata;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** {@link DbDialect} implementation for PostgreSQL 16+. */
public final class PostgresDialect implements DbDialect {

  /** Singleton {@link PostgresDialect} instance. */
  public static final PostgresDialect INSTANCE = new PostgresDialect();

  private static final String HIBERNATE_DIALECT = "org.hibernate.dialect.PostgreSQLDialect";

  private static final String COLUMNS_QUERY =
      "SELECT column_name, data_type, udt_name "
          + "FROM information_schema.columns "
          + "WHERE table_schema = ? AND table_name = ? "
          + "ORDER BY ordinal_position";

  private static final Set<String> NUMERIC_DATA_TYPES =
      Set.of(
          "smallint",
          "integer",
          "bigint",
          "numeric",
          "decimal",
          "real",
          "double precision",
          "smallserial",
          "serial",
          "bigserial");

  private static final Set<String> NUMERIC_UDT_NAMES =
      Set.of("int2", "int4", "int8", "numeric", "float4", "float8");

  private static final Set<String> TEMPORAL_WATERMARK_DATA_TYPES =
      Set.of("timestamp without time zone", "timestamp with time zone", "date");

  private static final Set<String> TEMPORAL_WATERMARK_UDT_NAMES =
      Set.of("timestamp", "timestamptz", "date");

  private static final Set<String> TEXT_DATA_TYPES =
      Set.of("character varying", "varchar", "character", "char", "text", "bpchar");

  private static final Set<String> TEXT_UDT_NAMES = Set.of("varchar", "bpchar", "text", "char");

  private static final Map<String, String> PG_TEMPORAL_TYPES =
      Map.ofEntries(
          Map.entry("java.time.LocalDate", "date"),
          Map.entry("java.sql.Date", "date"),
          Map.entry("java.time.LocalDateTime", "timestamp"),
          Map.entry("java.sql.Timestamp", "timestamp"),
          Map.entry("java.util.Date", "timestamptz"),
          Map.entry("java.time.Instant", "timestamptz"),
          Map.entry("java.time.OffsetDateTime", "timestamptz"),
          Map.entry("java.time.ZonedDateTime", "timestamptz"),
          Map.entry("java.time.LocalTime", "time"),
          Map.entry("java.sql.Time", "time"));

  /** Creates a {@link PostgresDialect}. */
  public PostgresDialect() {}

  @Override
  public DialectId id() {
    return DialectId.POSTGRESQL;
  }

  @Override
  public String displayName() {
    return "PostgreSQL";
  }

  @Override
  public String hibernateDialectClassName() {
    return HIBERNATE_DIALECT;
  }

  @Override
  public String defaultSchema(Connection connection, String configuredSchema) {
    return configuredSchema == null || configuredSchema.isBlank() ? "public" : configuredSchema;
  }

  @Override
  public String quoteIdentifier(String identifier) {
    if (identifier == null || identifier.isBlank()) {
      throw new IllegalArgumentException("SQL identifier must not be blank");
    }
    if (identifier.indexOf('\0') >= 0) {
      throw new IllegalArgumentException("SQL identifier must not contain NUL bytes");
    }
    return '"' + identifier.replace("\"", "\"\"") + '"';
  }

  @Override
  public void configureReadOnlySession(Connection connection, int statementTimeoutSeconds)
      throws SQLException {
    long timeoutMs = Math.multiplyExact((long) statementTimeoutSeconds, 1000L);
    connection.setReadOnly(true);
    connection.setAutoCommit(false);
    try (Statement stmt = connection.createStatement()) {
      stmt.execute("SET TRANSACTION READ ONLY");
      stmt.execute("SET LOCAL statement_timeout = " + timeoutMs);
    }
  }

  @Override
  public String informationSchemaColumnsQuery() {
    return COLUMNS_QUERY;
  }

  @Override
  public boolean isNumericType(ColumnMetadata col) {
    String dt = normalize(col.dataType());
    String udt = normalize(col.udtName());
    return NUMERIC_DATA_TYPES.contains(dt) || NUMERIC_UDT_NAMES.contains(udt);
  }

  @Override
  public boolean isUserDefinedEnumType(ColumnMetadata col) {
    return "user-defined".equalsIgnoreCase(col.dataType());
  }

  @Override
  public boolean isTemporalWatermarkType(ColumnMetadata col) {
    String dt = normalize(col.dataType());
    String udt = normalize(col.udtName());
    return TEMPORAL_WATERMARK_DATA_TYPES.contains(dt) || TEMPORAL_WATERMARK_UDT_NAMES.contains(udt);
  }

  @Override
  public boolean isTextType(ColumnMetadata col) {
    return TEXT_DATA_TYPES.contains(normalize(col.dataType()))
        || TEXT_UDT_NAMES.contains(normalize(col.udtName()));
  }

  @Override
  public boolean isUuidType(ColumnMetadata col) {
    return "uuid".equals(normalize(col.udtName())) || "uuid".equals(normalize(col.dataType()));
  }

  @Override
  public String castAsTextExpr(String quotedColumn) {
    return quotedColumn + "::text";
  }

  @Override
  public String stringPreviewExpr(String quotedColumn, int maxChars) {
    return "left(" + quotedColumn + ", " + maxChars + ")";
  }

  @Override
  public SqlFragment unknownEnumStringPredicate(
      String quotedCol, ColumnMetadata dbCol, EnumMapping enumMapping) {
    String expr = castAsTextExpr(quotedCol);
    String predicate = quotedCol + " IS NOT NULL AND " + expr + " <> ALL (?)";
    return new SqlFragment(predicate, List.of(SqlParam.textArray(enumMapping.constants())));
  }

  @Override
  public SqlFragment enumOrdinalOutOfRangePredicate(String quotedCol, int constantCount) {
    String predicate =
        quotedCol + " IS NOT NULL AND (" + quotedCol + " < 0 OR " + quotedCol + " >= ?)";
    return new SqlFragment(predicate, List.of(SqlParam.ofInt(constantCount)));
  }

  @Override
  public SqlFragment stringExceedsLengthPredicate(String quotedCol, int maxLength) {
    return new SqlFragment(
        "char_length(" + quotedCol + ") > ?", List.of(SqlParam.ofInt(maxLength)));
  }

  @Override
  public SqlFragment numericOverflowPredicate(String quotedCol, BigDecimal min, BigDecimal max) {
    String predicate =
        quotedCol + " IS NOT NULL AND (" + quotedCol + " < ? OR " + quotedCol + " > ?)";
    return new SqlFragment(
        predicate, List.of(SqlParam.ofBigDecimal(min), SqlParam.ofBigDecimal(max)));
  }

  @Override
  public SqlFragment invalidUuidPredicate(String quotedCol, String canonicalUuidRegex) {
    String expr = castAsTextExpr(quotedCol);
    String predicate = quotedCol + " IS NOT NULL AND " + expr + " !~* ?";
    return new SqlFragment(predicate, List.of(SqlParam.ofString(canonicalUuidRegex)));
  }

  @Override
  public String checkTemporalCompatibility(ColumnMapping column, ColumnMetadata dbCol) {
    if (isNumericType(dbCol)) {
      return "Column "
          + dbCol.name()
          + " has numeric database type '"
          + dbCol.dataType()
          + "' but is mapped as temporal '"
          + column.javaType()
          + "'; skipping RG008.";
    }
    return null;
  }

  @Override
  public SqlFragment invalidTemporalPredicate(String quotedCol, String javaType) {
    String pgTargetType = PG_TEMPORAL_TYPES.get(javaType);
    if (pgTargetType == null) {
      throw new IllegalStateException(
          "RG008 cannot build probe for unsupported temporal type: " + javaType);
    }
    String expr = castAsTextExpr(quotedCol);
    String predicate = quotedCol + " IS NOT NULL AND NOT pg_input_is_valid(" + expr + ", ?)";
    return new SqlFragment(predicate, List.of(SqlParam.ofString(pgTargetType)));
  }

  @Override
  public String checkJsonCompatibility(ColumnMapping column, ColumnMetadata dbCol) {
    if (isNumericType(dbCol)) {
      return "Column "
          + dbCol.name()
          + " has numeric database type '"
          + dbCol.dataType()
          + "' but is mapped as JSON; skipping RG009.";
    }
    return null;
  }

  @Override
  public SqlFragment invalidJsonShapePredicate(String quotedCol, JsonShape shape) {
    String expr = castAsTextExpr(quotedCol);
    if (shape == JsonShape.ANY) {
      String predicate = quotedCol + " IS NOT NULL AND NOT pg_input_is_valid(" + expr + ", ?)";
      return new SqlFragment(predicate, List.of(SqlParam.ofString("jsonb")));
    }
    String expectedType = shape == JsonShape.ARRAY ? "array" : "object";
    String predicate =
        quotedCol
            + " IS NOT NULL AND CASE WHEN pg_input_is_valid("
            + expr
            + ", ?) THEN jsonb_typeof("
            + quotedCol
            + "::jsonb) <> ? ELSE true END";
    return new SqlFragment(
        predicate, List.of(SqlParam.ofString("jsonb"), SqlParam.ofString(expectedType)));
  }

  @Override
  public String checkForeignKeyCompatibility(
      ColumnMapping column, ColumnMetadata sourceCol, ColumnMetadata targetCol) {
    if (areForeignKeyTypesComparable(sourceCol, targetCol)) {
      return null;
    }
    ForeignKeyTarget target = column.foreignKeyTarget();
    String targetName =
        target == null ? targetCol.name() : target.targetTable() + "." + targetCol.name();
    return "Foreign key column '"
        + sourceCol.name()
        + "' ("
        + sourceCol.dataType()
        + ") is not type-compatible with target column '"
        + targetName
        + "' ("
        + targetCol.dataType()
        + "); skipping RG010.";
  }

  @Override
  public SqlFragment watermarkPredicate(String qualifiedCol, Instant changedSince) {
    return new SqlFragment(qualifiedCol + " >= ?", List.of(SqlParam.ofTimestamp(changedSince)));
  }

  /** Returns the PostgreSQL target type name used by {@code RG008} for {@code javaType}. */
  public static String temporalTargetTypeName(String javaType) {
    return PG_TEMPORAL_TYPES.getOrDefault(javaType, "timestamp");
  }

  private boolean areForeignKeyTypesComparable(ColumnMetadata source, ColumnMetadata target) {
    if (isNumericType(source) && isNumericType(target)) {
      return true;
    }
    if (isUuidType(source) || isUuidType(target)) {
      return isUuidType(source) && isUuidType(target);
    }
    if (isTextType(source) && isTextType(target)) {
      return true;
    }
    String srcUdt = normalize(source.udtName());
    String tgtUdt = normalize(target.udtName());
    if (!srcUdt.isEmpty() && srcUdt.equals(tgtUdt)) {
      return true;
    }
    String srcDt = normalize(source.dataType());
    String tgtDt = normalize(target.dataType());
    return !srcDt.isEmpty() && srcDt.equals(tgtDt);
  }

  private static String normalize(String value) {
    return value == null ? "" : value.toLowerCase(Locale.ROOT);
  }
}
