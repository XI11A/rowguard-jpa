package io.github.xi11a.rowguard.dialect;

import io.github.xi11a.rowguard.model.ColumnMapping;
import io.github.xi11a.rowguard.model.EnumMapping;
import io.github.xi11a.rowguard.model.JsonShape;
import io.github.xi11a.rowguard.sql.SchemaIntrospector.ColumnMetadata;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;

/**
 * Database-specific SQL dialect abstraction isolating identifier quoting, read-only session setup,
 * {@code information_schema} introspection, type checks, and pushdown predicate expressions.
 */
public interface DbDialect {

  /** Canonical dialect identifier. */
  DialectId id();

  /** Human-readable database product name (for example {@code "PostgreSQL"}). */
  String displayName();

  /**
   * Fully qualified Hibernate {@code Dialect} class name used during offline metadata extraction.
   */
  String hibernateDialectClassName();

  /**
   * Resolves the effective schema or catalog name for {@code connection}.
   *
   * @param connection active JDBC connection
   * @param configuredSchema user-configured schema, or {@code null}/blank
   * @return effective schema/catalog name
   * @throws SQLException if reading connection metadata fails
   */
  String defaultSchema(Connection connection, String configuredSchema) throws SQLException;

  /**
   * Safely quotes a schema, table, or column identifier for this dialect.
   *
   * @param identifier raw database identifier
   * @return quoted identifier
   */
  String quoteIdentifier(String identifier);

  /**
   * Quotes and qualifies {@code schema.table} for this dialect.
   *
   * @param schema verified schema name
   * @param table verified table name
   * @return qualified, quoted table reference
   */
  default String qualifiedTable(String schema, String table) {
    return quoteIdentifier(schema) + "." + quoteIdentifier(table);
  }

  /**
   * Configures {@code connection} as strictly read-only with a local statement/query timeout.
   *
   * @param connection open JDBC connection
   * @param statementTimeoutSeconds positive statement timeout in seconds
   * @throws SQLException if configuring read-only mode fails
   */
  void configureReadOnlySession(Connection connection, int statementTimeoutSeconds)
      throws SQLException;

  /**
   * Returns a parameterized {@code SELECT} query returning {@code column_name, data_type, udt_name}
   * (ordered by {@code ordinal_position}) for {@code table_schema = ? AND table_name = ?}.
   */
  String informationSchemaColumnsQuery();

  /** Returns {@code true} if {@code col} is a numeric column type. */
  boolean isNumericType(ColumnMetadata col);

  /** Returns {@code true} if {@code col} is a database-level user-defined or native enum type. */
  boolean isUserDefinedEnumType(ColumnMetadata col);

  /** Returns {@code true} if {@code col} is a date/timestamp column valid for watermarks. */
  boolean isTemporalWatermarkType(ColumnMetadata col);

  /** Returns {@code true} if {@code col} is a character/text column type. */
  boolean isTextType(ColumnMetadata col);

  /** Returns {@code true} if {@code col} is a native UUID column type. */
  boolean isUuidType(ColumnMetadata col);

  /**
   * Returns a SQL expression casting/converting {@code quotedColumn} to text for observation.
   *
   * @param quotedColumn dialect-quoted column identifier
   * @return text expression
   */
  String castAsTextExpr(String quotedColumn);

  /**
   * Returns a SQL preview expression truncating text values to at most {@code maxChars} characters.
   *
   * @param quotedColumn dialect-quoted column identifier
   * @param maxChars positive preview length
   * @return preview SQL expression
   */
  String stringPreviewExpr(String quotedColumn, int maxChars);

  /** Builds the {@code RG001} unknown-enum-string predicate. */
  SqlFragment unknownEnumStringPredicate(
      String quotedCol, ColumnMetadata dbCol, EnumMapping enumMapping);

  /** Builds the {@code RG002} out-of-range enum ordinal predicate. */
  SqlFragment enumOrdinalOutOfRangePredicate(String quotedCol, int constantCount);

  /** Builds the {@code RG005} string-exceeds-length predicate. */
  SqlFragment stringExceedsLengthPredicate(String quotedCol, int maxLength);

  /** Builds the {@code RG006} numeric-overflow predicate. */
  SqlFragment numericOverflowPredicate(String quotedCol, BigDecimal min, BigDecimal max);

  /** Builds the {@code RG007} invalid-UUID predicate. */
  SqlFragment invalidUuidPredicate(String quotedCol, String canonicalUuidRegex);

  /** Checks temporal column compatibility for {@code RG008}. */
  String checkTemporalCompatibility(ColumnMapping column, ColumnMetadata dbCol);

  /** Builds the {@code RG008} invalid-temporal-format predicate. */
  SqlFragment invalidTemporalPredicate(String quotedCol, String javaType);

  /** Checks JSON column compatibility for {@code RG009}. */
  String checkJsonCompatibility(ColumnMapping column, ColumnMetadata dbCol);

  /** Builds the {@code RG009} invalid-JSON-shape predicate. */
  SqlFragment invalidJsonShapePredicate(String quotedCol, JsonShape shape);

  /** Checks source/target column type compatibility for {@code RG010}. */
  String checkForeignKeyCompatibility(
      ColumnMapping column, ColumnMetadata sourceCol, ColumnMetadata targetCol);

  /** Builds the {@code RG012}/{@code --changed-since} watermark filter fragment. */
  SqlFragment watermarkPredicate(String qualifiedCol, Instant changedSince);
}
