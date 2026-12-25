package io.github.xi11a.rowguard.rule;

import io.github.xi11a.rowguard.model.ColumnMapping;
import io.github.xi11a.rowguard.model.EntityMapping;
import io.github.xi11a.rowguard.model.JsonShape;
import io.github.xi11a.rowguard.model.Severity;
import io.github.xi11a.rowguard.sql.SchemaIntrospector.ColumnMetadata;
import io.github.xi11a.rowguard.sql.SqlIdentifier;

/**
 * {@code RG009}: Detects invalid JSON syntax or mismatched top-level JSON structure ({@code object}
 * vs {@code array}) in JSON-mapped columns using PostgreSQL 16 {@code pg_input_is_valid} and {@code
 * jsonb_typeof}.
 */
public final class InvalidJsonShapeRule implements Rule {

  @Override
  public String id() {
    return "RG009";
  }

  @Override
  public String title() {
    return "INVALID_JSON_SHAPE";
  }

  @Override
  public Severity severity() {
    return Severity.ERROR;
  }

  @Override
  public String description() {
    return "JSON column contains malformed JSON or a top-level shape incompatible with the Java type.";
  }

  @Override
  public boolean appliesTo(ColumnMapping column, RuleContext context) {
    return !column.hasConverter() && column.jsonShape() != JsonShape.NONE;
  }

  @Override
  public String checkTypeCompatibility(ColumnMapping column, ColumnMetadata dbColumn) {
    return checkTypeCompatibility(column, dbColumn, RuleContext.defaults());
  }

  @Override
  public String checkTypeCompatibility(
      ColumnMapping column, ColumnMetadata dbColumn, RuleContext context) {
    return context.dialect().checkJsonCompatibility(column, dbColumn);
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
    var fragment = dialect.invalidJsonShapePredicate(quotedCol, column.jsonShape());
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
    String expectation =
        column.jsonShape() == JsonShape.ANY
            ? "valid JSON"
            : "JSON " + expectedJsonbType(column.jsonShape());
    return "Column '"
        + column.column()
        + "' on "
        + entity.entityName()
        + " contains value '"
        + observedValue
        + "' incompatible with expected "
        + expectation
        + ".";
  }

  @Override
  public String suggestedSql(
      String schema,
      String table,
      String dbColumnName,
      ColumnMapping column,
      String observedValue) {
    String quotedCol = SqlIdentifier.quote(dbColumnName);
    String fallback = column.jsonShape() == JsonShape.ARRAY ? "'[]'::jsonb" : "'{}'::jsonb";
    return "UPDATE "
        + SqlIdentifier.qualifiedTable(schema, table)
        + " SET "
        + quotedCol
        + " = "
        + fallback
        + " WHERE NOT pg_input_is_valid("
        + quotedCol
        + "::text, 'jsonb');";
  }

  @Override
  public String hint(EntityMapping entity, ColumnMapping column) {
    return "Fix malformed JSON or align Java type on '"
        + column.attributePath()
        + "' with the stored JSON structure.";
  }

  private static String expectedJsonbType(JsonShape shape) {
    return switch (shape) {
      case OBJECT -> "object";
      case ARRAY -> "array";
      case ANY, NONE -> "jsonb";
    };
  }
}
