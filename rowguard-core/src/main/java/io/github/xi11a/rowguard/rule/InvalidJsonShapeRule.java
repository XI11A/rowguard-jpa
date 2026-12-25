package io.github.xi11a.rowguard.rule;

import io.github.xi11a.rowguard.model.ColumnMapping;
import io.github.xi11a.rowguard.model.EntityMapping;
import io.github.xi11a.rowguard.model.JsonShape;
import io.github.xi11a.rowguard.model.Severity;
import io.github.xi11a.rowguard.sql.SchemaIntrospector.ColumnMetadata;
import io.github.xi11a.rowguard.sql.SqlIdentifier;
import java.util.List;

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
    if (dbColumn.isNumeric()) {
      return "Column "
          + dbColumn.name()
          + " has numeric database type '"
          + dbColumn.dataType()
          + "' but is mapped as JSON; skipping RG009.";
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
    String quotedCol = SqlIdentifier.quote(dbColumnName);
    String expr = quotedCol + "::text";

    if (column.jsonShape() == JsonShape.ANY) {
      String predicate = quotedCol + " IS NOT NULL AND NOT pg_input_is_valid(" + expr + ", ?)";
      return Probe.of(
          schema, table, entity.idColumns(), expr, predicate, List.of(SqlParam.ofString("jsonb")));
    }

    String expectedType = expectedJsonbType(column.jsonShape());
    String predicate =
        quotedCol
            + " IS NOT NULL AND CASE WHEN pg_input_is_valid("
            + expr
            + ", ?) THEN jsonb_typeof("
            + quotedCol
            + "::jsonb) <> ? ELSE true END";
    return Probe.of(
        schema,
        table,
        entity.idColumns(),
        expr,
        predicate,
        List.of(SqlParam.ofString("jsonb"), SqlParam.ofString(expectedType)));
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
