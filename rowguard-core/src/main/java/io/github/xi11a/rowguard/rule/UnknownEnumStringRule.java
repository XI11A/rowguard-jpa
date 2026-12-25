package io.github.xi11a.rowguard.rule;

import io.github.xi11a.rowguard.model.ColumnMapping;
import io.github.xi11a.rowguard.model.EntityMapping;
import io.github.xi11a.rowguard.model.EnumStyle;
import io.github.xi11a.rowguard.model.JavaKind;
import io.github.xi11a.rowguard.model.Severity;
import io.github.xi11a.rowguard.sql.SchemaIntrospector.ColumnMetadata;
import io.github.xi11a.rowguard.sql.SqlIdentifier;

/**
 * {@code RG001}: Detects rows containing string values that do not match any constant of a
 * {@code @Enumerated(EnumType.STRING)} Java enum (case-sensitive, matching Hibernate).
 */
public final class UnknownEnumStringRule implements Rule {

  @Override
  public String id() {
    return "RG001";
  }

  @Override
  public String title() {
    return "UNKNOWN_ENUM_STRING";
  }

  @Override
  public Severity severity() {
    return Severity.ERROR;
  }

  @Override
  public String description() {
    return "Column holds a string value that is not a declared enum constant.";
  }

  @Override
  public boolean appliesTo(ColumnMapping column, RuleContext context) {
    return column.javaKind() == JavaKind.ENUM
        && !column.hasConverter()
        && column.enumMapping() != null
        && column.enumMapping().style() == EnumStyle.STRING;
  }

  @Override
  public String checkTypeCompatibility(ColumnMapping column, ColumnMetadata dbColumn) {
    return checkTypeCompatibility(column, dbColumn, RuleContext.defaults());
  }

  @Override
  public String checkTypeCompatibility(
      ColumnMapping column, ColumnMetadata dbColumn, RuleContext context) {
    if (context.dialect().isNumericType(dbColumn)) {
      return "Column "
          + dbColumn.name()
          + " has numeric database type '"
          + dbColumn.dataType()
          + "' but is mapped as EnumType.STRING; skipping RG001.";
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
    var dialect = context.dialect();
    String quotedCol = dialect.quoteIdentifier(dbColumnName);
    var fragment = dialect.unknownEnumStringPredicate(quotedCol, null, column.enumMapping());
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
    return "Column '"
        + column.column()
        + "' on "
        + entity.entityName()
        + " contains value '"
        + observedValue
        + "' which is not in "
        + column.enumMapping().constants();
  }

  @Override
  public String suggestedSql(
      String schema,
      String table,
      String dbColumnName,
      ColumnMapping column,
      String observedValue) {
    String firstConstant =
        column.enumMapping().constants().isEmpty()
            ? "VALID_VALUE"
            : column.enumMapping().constants().get(0);
    return "UPDATE "
        + SqlIdentifier.qualifiedTable(schema, table)
        + " SET "
        + SqlIdentifier.quote(dbColumnName)
        + " = '"
        + firstConstant.replace("'", "''")
        + "' WHERE "
        + SqlIdentifier.quote(dbColumnName)
        + "::text = '"
        + (observedValue == null ? "" : observedValue.replace("'", "''"))
        + "';";
  }

  @Override
  public String hint(EntityMapping entity, ColumnMapping column) {
    return "Update the row to one of "
        + column.enumMapping().constants()
        + " or add the missing constant to "
        + simpleName(column.javaType())
        + ".";
  }

  private static String simpleName(String fqcn) {
    int dot = fqcn.lastIndexOf('.');
    return dot >= 0 ? fqcn.substring(dot + 1) : fqcn;
  }
}
