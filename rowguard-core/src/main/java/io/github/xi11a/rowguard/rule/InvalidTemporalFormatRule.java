package io.github.xi11a.rowguard.rule;

import io.github.xi11a.rowguard.model.ColumnMapping;
import io.github.xi11a.rowguard.model.EntityMapping;
import io.github.xi11a.rowguard.model.Severity;
import io.github.xi11a.rowguard.sql.SchemaIntrospector.ColumnMetadata;
import io.github.xi11a.rowguard.sql.SqlIdentifier;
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
    return checkTypeCompatibility(column, dbColumn, RuleContext.defaults());
  }

  @Override
  public String checkTypeCompatibility(
      ColumnMapping column, ColumnMetadata dbColumn, RuleContext context) {
    return context.dialect().checkTemporalCompatibility(column, dbColumn);
  }

  @Override
  public Probe buildProbe(
      EntityMapping entity,
      ColumnMapping column,
      String schema,
      String table,
      String dbColumnName,
      RuleContext context) {
    var dialect = context.dialect();
    String quotedCol = dialect.quoteIdentifier(dbColumnName);
    var fragment = dialect.invalidTemporalPredicate(quotedCol, column.javaType());
    return Probe.of(
        dialect,
        schema,
        table,
        entity.idColumns(),
        dialect.castAsTextExpr(quotedCol),
        fragment.sql(),
        fragment.params());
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
