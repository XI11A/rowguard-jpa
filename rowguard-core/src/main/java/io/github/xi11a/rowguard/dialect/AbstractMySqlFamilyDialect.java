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
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Shared SQL dialect mechanics for MySQL 8.x and MariaDB 11.x databases. */
abstract class AbstractMySqlFamilyDialect implements DbDialect {

  private static final String COLUMNS_QUERY =
      "SELECT COLUMN_NAME AS column_name, DATA_TYPE AS data_type, COLUMN_TYPE AS udt_name "
          + "FROM information_schema.COLUMNS "
          + "WHERE TABLE_SCHEMA = ? AND TABLE_NAME = ? "
          + "ORDER BY ORDINAL_POSITION";

  private static final Set<String> NUMERIC_DATA_TYPES =
      Set.of(
          "tinyint",
          "smallint",
          "mediumint",
          "int",
          "integer",
          "bigint",
          "decimal",
          "numeric",
          "dec",
          "fixed",
          "float",
          "double",
          "double precision",
          "real",
          "bit",
          "year");

  private static final Set<String> TEMPORAL_WATERMARK_DATA_TYPES =
      Set.of("timestamp", "datetime", "date");

  private static final Set<String> TEXT_DATA_TYPES =
      Set.of("varchar", "char", "tinytext", "text", "mediumtext", "longtext", "enum", "set");

  private static final String CASE_INSENSITIVE_UUID_REGEX =
      "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$";

  @Override
  public String defaultSchema(Connection connection, String configuredSchema) throws SQLException {
    if (configuredSchema != null && !configuredSchema.isBlank()) {
      return configuredSchema.trim();
    }
    if (connection != null) {
      String catalog = connection.getCatalog();
      if (catalog != null && !catalog.isBlank()) {
        return catalog;
      }
      String schema = connection.getSchema();
      if (schema != null && !schema.isBlank()) {
        return schema;
      }
    }
    throw new SQLException(
        "Unable to determine " + displayName() + " schema/catalog; specify --schema explicitly.");
  }

  @Override
  public String quoteIdentifier(String identifier) {
    if (identifier == null || identifier.isBlank()) {
      throw new IllegalArgumentException("SQL identifier must not be blank");
    }
    if (identifier.indexOf('\0') >= 0) {
      throw new IllegalArgumentException("SQL identifier must not contain NUL bytes");
    }
    return '`' + identifier.replace("`", "``") + '`';
  }

  @Override
  public String informationSchemaColumnsQuery() {
    return COLUMNS_QUERY;
  }

  @Override
  public boolean isNumericType(ColumnMetadata col) {
    return NUMERIC_DATA_TYPES.contains(normalize(col.dataType()));
  }

  @Override
  public boolean isUserDefinedEnumType(ColumnMetadata col) {
    return "enum".equals(normalize(col.dataType()));
  }

  @Override
  public boolean isTemporalWatermarkType(ColumnMetadata col) {
    return TEMPORAL_WATERMARK_DATA_TYPES.contains(normalize(col.dataType()));
  }

  @Override
  public boolean isTextType(ColumnMetadata col) {
    return TEXT_DATA_TYPES.contains(normalize(col.dataType()));
  }

  @Override
  public boolean isUuidType(ColumnMetadata col) {
    return "uuid".equals(normalize(col.dataType()));
  }

  @Override
  public String castAsTextExpr(String quotedColumn) {
    return "CAST(" + quotedColumn + " AS CHAR)";
  }

  @Override
  public String stringPreviewExpr(String quotedColumn, int maxChars) {
    return "LEFT(" + castAsTextExpr(quotedColumn) + ", " + maxChars + ")";
  }

  @Override
  public SqlFragment unknownEnumStringPredicate(
      String quotedCol, ColumnMetadata dbCol, EnumMapping enumMapping) {
    List<String> constants = enumMapping == null ? List.of() : enumMapping.constants();
    if (constants.isEmpty()) {
      return new SqlFragment(quotedCol + " IS NOT NULL", List.of());
    }
    String textExpr =
        "CONVERT(" + castAsTextExpr(quotedCol) + " USING utf8mb4) COLLATE utf8mb4_bin";
    StringBuilder placeholders = new StringBuilder();
    List<SqlParam> params = new ArrayList<>(constants.size());
    for (int i = 0; i < constants.size(); i++) {
      if (i > 0) {
        placeholders.append(", ");
      }
      placeholders.append("?");
      params.add(SqlParam.ofString(constants.get(i)));
    }
    String predicate =
        quotedCol + " IS NOT NULL AND " + textExpr + " NOT IN (" + placeholders + ")";
    return new SqlFragment(predicate, params);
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
        quotedCol + " IS NOT NULL AND CHAR_LENGTH(" + quotedCol + ") > ?",
        List.of(SqlParam.ofInt(maxLength)));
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
    String textExpr = castAsTextExpr(quotedCol);
    String predicate = quotedCol + " IS NOT NULL AND NOT (" + textExpr + " REGEXP ?)";
    return new SqlFragment(predicate, List.of(SqlParam.ofString(CASE_INSENSITIVE_UUID_REGEX)));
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
    String textExpr = castAsTextExpr(quotedCol);
    return switch (javaType) {
      case "java.time.LocalDate", "java.sql.Date" ->
          new SqlFragment(
              quotedCol
                  + " IS NOT NULL AND NOT ("
                  + textExpr
                  + " REGEXP ? AND DATE_ADD(STR_TO_DATE("
                  + textExpr
                  + ", ?), INTERVAL 0 DAY) IS NOT NULL)",
              List.of(
                  SqlParam.ofString("^[0-9]{4}-[0-9]{2}-[0-9]{2}$"),
                  SqlParam.ofString("%Y-%m-%d")));
      case "java.time.LocalTime", "java.sql.Time" ->
          new SqlFragment(
              quotedCol
                  + " IS NOT NULL AND NOT ("
                  + textExpr
                  + " REGEXP ? AND STR_TO_DATE(SUBSTRING_INDEX("
                  + textExpr
                  + ", '.', 1), ?) IS NOT NULL)",
              List.of(
                  SqlParam.ofString("^[0-9]{2}:[0-9]{2}:[0-9]{2}(\\.[0-9]+)?$"),
                  SqlParam.ofString("%H:%i:%s")));
      case "java.time.LocalDateTime", "java.sql.Timestamp", "java.util.Date" ->
          new SqlFragment(
              quotedCol
                  + " IS NOT NULL AND NOT ("
                  + textExpr
                  + " REGEXP ? AND DATE_ADD(STR_TO_DATE(REPLACE(LEFT("
                  + textExpr
                  + ", 19), 'T', ' '), ?), INTERVAL 0 SECOND) IS NOT NULL)",
              List.of(
                  SqlParam.ofString(
                      "^[0-9]{4}-[0-9]{2}-[0-9]{2}[T ][0-9]{2}:[0-9]{2}:[0-9]{2}(\\.[0-9]+)?$"),
                  SqlParam.ofString("%Y-%m-%d %H:%i:%s")));
      case "java.time.Instant", "java.time.OffsetDateTime", "java.time.ZonedDateTime" ->
          new SqlFragment(
              quotedCol
                  + " IS NOT NULL AND NOT ("
                  + textExpr
                  + " REGEXP ? AND DATE_ADD(STR_TO_DATE(REPLACE(LEFT("
                  + textExpr
                  + ", 19), 'T', ' '), ?), INTERVAL 0 SECOND) IS NOT NULL)",
              List.of(
                  SqlParam.ofString(
                      "^[0-9]{4}-[0-9]{2}-[0-9]{2}[T ][0-9]{2}:[0-9]{2}:[0-9]{2}(\\.[0-9]+)?(Z|[+-][0-9]{2}:?[0-9]{2})?$"),
                  SqlParam.ofString("%Y-%m-%d %H:%i:%s")));
      default ->
          throw new IllegalStateException(
              "RG008 cannot build probe for unsupported temporal type: " + javaType);
    };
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
    if (shape == JsonShape.ANY) {
      return new SqlFragment(
          quotedCol + " IS NOT NULL AND JSON_VALID(" + quotedCol + ") = 0", List.of());
    }
    String expectedType = shape == JsonShape.ARRAY ? "ARRAY" : "OBJECT";
    String predicate =
        quotedCol
            + " IS NOT NULL AND CASE WHEN JSON_VALID("
            + quotedCol
            + ") = 1 THEN JSON_TYPE("
            + quotedCol
            + ") <> ? ELSE TRUE END";
    return new SqlFragment(predicate, List.of(SqlParam.ofString(expectedType)));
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
    String srcDt = normalize(source.dataType());
    String tgtDt = normalize(target.dataType());
    return !srcDt.isEmpty() && srcDt.equals(tgtDt);
  }

  private static String normalize(String value) {
    return value == null ? "" : value.toLowerCase(Locale.ROOT);
  }
}
