package io.github.xi11a.rowguard.rule;

import io.github.xi11a.rowguard.model.ColumnMapping;
import io.github.xi11a.rowguard.model.EntityMapping;
import io.github.xi11a.rowguard.model.Severity;
import io.github.xi11a.rowguard.sql.SchemaIntrospector.ColumnMetadata;
import io.github.xi11a.rowguard.sql.SqlIdentifier;
import java.util.List;
import java.util.Map;

/**
 * {@code RG008}: Detects text-backed or unvalidated temporal columns holding values that cannot be
 * parsed as the mapped Java date/time type ({@code LocalDate}, {@code LocalDateTime}, {@code
 * LocalTime}, {@code Instant}, {@code OffsetDateTime}, {@code ZonedDateTime}, or {@code
 * java.util.Date}/SQL temporal types). Uses PostgreSQL 16 {@code pg_input_is_valid}.
 */
public final class InvalidTemporalFormatRule implements Rule {

  private static final Map<String, String> PG_TYPE_BY_JAVA_TYPE =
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

  @Override
  public String id() {
    return "RG008";
  }

  @Override
  public String title() {
    return "INVALID_TEMPORAL_FORMAT";
  }

  @Override
  public Severity severity() {
    return Severity.ERROR;
  }

  @Override
  public String description() {
    return "Column holds a value that cannot be parsed as the mapped Java temporal type.";
  }

  @Override
  public boolean appliesTo(ColumnMapping column, RuleContext context) {
    return !column.hasConverter() && PG_TYPE_BY_JAVA_TYPE.containsKey(column.javaType());
  }

  @Override
  public String checkTypeCompatibility(ColumnMapping column, ColumnMetadata dbColumn) {
    if (dbColumn.isNumeric()) {
      return "Column "
          + dbColumn.name()
          + " has numeric database type '"
          + dbColumn.dataType()
          + "' but is mapped as temporal '"
          + column.javaType()
          + "'; skipping RG008.";
    }
    return null;
  }

  @Override
  public Probe buildProbe(
      EntityMapping entity,
      ColumnMapping column,
      String schema,
      String table,
      String dbColumnName,
      RuleContext context) {
    String pgTargetType = PG_TYPE_BY_JAVA_TYPE.get(column.javaType());
    if (pgTargetType == null) {
      throw new IllegalStateException(
          "RG008 cannot build probe for unsupported temporal type: " + column.javaType());
    }
    String quotedCol = SqlIdentifier.quote(dbColumnName);
    String expr = quotedCol + "::text";
    String predicate = quotedCol + " IS NOT NULL AND NOT pg_input_is_valid(" + expr + ", ?)";
    return Probe.of(
        schema,
        table,
        entity.idColumns(),
        expr,
        predicate,
        List.of(SqlParam.ofString(pgTargetType)));
  }

  @Override
  public String formatMessage(EntityMapping entity, ColumnMapping column, String observedValue) {
    String pgType = PG_TYPE_BY_JAVA_TYPE.getOrDefault(column.javaType(), "timestamp");
    return "Column '"
        + column.column()
        + "' on "
        + entity.entityName()
        + " contains invalid "
        + pgType
        + " value '"
        + observedValue
        + "' for Java type '"
        + column.javaType()
        + "'.";
  }

  @Override
  public String suggestedSql(
      String schema,
      String table,
      String dbColumnName,
      ColumnMapping column,
      String observedValue) {
    String pgType = PG_TYPE_BY_JAVA_TYPE.getOrDefault(column.javaType(), "timestamp");
    String quotedCol = SqlIdentifier.quote(dbColumnName);
    return "UPDATE "
        + SqlIdentifier.qualifiedTable(schema, table)
        + " SET "
        + quotedCol
        + " = <valid_"
        + pgType
        + "> WHERE NOT pg_input_is_valid("
        + quotedCol
        + "::text, '"
        + pgType
        + "');";
  }

  @Override
  public String hint(EntityMapping entity, ColumnMapping column) {
    return "Clean up invalid date/time strings on '"
        + column.attributePath()
        + "' and migrate the column to a native PostgreSQL temporal type.";
  }
}
