package io.github.xi11a.rowguard.rule;

import io.github.xi11a.rowguard.model.ColumnMapping;
import io.github.xi11a.rowguard.model.EntityMapping;
import io.github.xi11a.rowguard.model.Severity;
import io.github.xi11a.rowguard.sql.SchemaIntrospector.ColumnMetadata;
import io.github.xi11a.rowguard.sql.SqlIdentifier;
import java.util.List;
import java.util.UUID;

/**
 * {@code RG007}: Detects malformed or unparseable UUID values in columns mapped to {@link UUID}.
 */
public final class InvalidUuidRule implements Rule {

  /** Canonical 8-4-4-4-12 hyphenated hexadecimal UUID pattern (case-insensitive). */
  public static final String CANONICAL_UUID_REGEX =
      "^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$";

  @Override
  public String id() {
    return "RG007";
  }

  @Override
  public String title() {
    return "INVALID_UUID";
  }

  @Override
  public Severity severity() {
    return Severity.ERROR;
  }

  @Override
  public String description() {
    return "Column contains a string that is not a valid canonical UUID.";
  }

  @Override
  public boolean appliesTo(ColumnMapping column, RuleContext context) {
    return !column.hasConverter() && UUID.class.getName().equals(column.javaType());
  }

  @Override
  public String checkTypeCompatibility(ColumnMapping column, ColumnMetadata dbColumn) {
    if (dbColumn.isNumeric()) {
      return "Column "
          + dbColumn.name()
          + " has numeric database type '"
          + dbColumn.dataType()
          + "' but is mapped as java.util.UUID; skipping RG007.";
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
    String predicate = quotedCol + " IS NOT NULL AND " + expr + " !~* ?";
    return Probe.of(
        schema,
        table,
        entity.idColumns(),
        expr,
        predicate,
        List.of(SqlParam.ofString(CANONICAL_UUID_REGEX)));
  }

  @Override
  public String formatMessage(EntityMapping entity, ColumnMapping column, String observedValue) {
    return "Column '"
        + column.column()
        + "' on "
        + entity.entityName()
        + " contains invalid UUID value '"
        + observedValue
        + "'.";
  }

  @Override
  public String suggestedSql(
      String schema,
      String table,
      String dbColumnName,
      ColumnMapping column,
      String observedValue) {
    String quotedCol = SqlIdentifier.quote(dbColumnName);
    return "UPDATE "
        + SqlIdentifier.qualifiedTable(schema, table)
        + " SET "
        + quotedCol
        + " = <valid_uuid> WHERE "
        + quotedCol
        + "::text !~* '"
        + CANONICAL_UUID_REGEX
        + "';";
  }

  @Override
  public String hint(EntityMapping entity, ColumnMapping column) {
    return "Fix malformed UUID strings on '"
        + column.attributePath()
        + "' or convert the PostgreSQL column to native uuid type.";
  }
}
