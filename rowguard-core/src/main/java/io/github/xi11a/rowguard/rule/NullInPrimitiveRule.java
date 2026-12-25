package io.github.xi11a.rowguard.rule;

import io.github.xi11a.rowguard.model.ColumnMapping;
import io.github.xi11a.rowguard.model.EntityMapping;
import io.github.xi11a.rowguard.model.Severity;
import io.github.xi11a.rowguard.sql.SqlIdentifier;
import java.util.List;

/**
 * {@code RG003}: Detects {@code NULL} values in columns mapped to Java primitive fields (which
 * cause Hibernate {@code PropertyAccessException} on load).
 */
public final class NullInPrimitiveRule implements Rule {

  @Override
  public String id() {
    return "RG003";
  }

  @Override
  public String title() {
    return "NULL_IN_PRIMITIVE";
  }

  @Override
  public Severity severity() {
    return Severity.ERROR;
  }

  @Override
  public String description() {
    return "Column contains NULL for a primitive Java field.";
  }

  @Override
  public boolean appliesTo(ColumnMapping column, RuleContext context) {
    return column.javaPrimitive()
        && !column.hasConverter()
        && !column.partOfSubclassInSingleTable();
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
    return Probe.of(
        dialect, schema, table, entity.idColumns(), null, quotedCol + " IS NULL", List.of());
  }

  @Override
  public String formatMessage(EntityMapping entity, ColumnMapping column, String observedValue) {
    return "Column '"
        + column.column()
        + "' on "
        + entity.entityName()
        + " is NULL, but field '"
        + column.attributePath()
        + "' has primitive type '"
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
    String quotedCol = SqlIdentifier.quote(dbColumnName);
    String defaultLiteral = defaultLiteralForPrimitive(column.javaType());
    return "UPDATE "
        + SqlIdentifier.qualifiedTable(schema, table)
        + " SET "
        + quotedCol
        + " = "
        + defaultLiteral
        + " WHERE "
        + quotedCol
        + " IS NULL;";
  }

  @Override
  public String hint(EntityMapping entity, ColumnMapping column) {
    return "Backfill NULL rows and add NOT NULL constraint, or change '"
        + column.attributePath()
        + "' to a nullable wrapper type.";
  }

  private static String defaultLiteralForPrimitive(String javaType) {
    return switch (javaType) {
      case "boolean" -> "false";
      case "char" -> "' '";
      default -> "0";
    };
  }
}
