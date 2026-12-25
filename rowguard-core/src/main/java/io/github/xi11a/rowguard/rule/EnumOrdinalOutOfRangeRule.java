package io.github.xi11a.rowguard.rule;

import io.github.xi11a.rowguard.model.ColumnMapping;
import io.github.xi11a.rowguard.model.EntityMapping;
import io.github.xi11a.rowguard.model.EnumStyle;
import io.github.xi11a.rowguard.model.JavaKind;
import io.github.xi11a.rowguard.model.Severity;
import io.github.xi11a.rowguard.sql.SchemaIntrospector.ColumnMetadata;
import io.github.xi11a.rowguard.sql.SqlIdentifier;

/**
 * {@code RG002}: Detects rows with numeric ordinals {@code < 0} or {@code >= constants.size()} for
 * an {@code @Enumerated(EnumType.ORDINAL)} column.
 */
public final class EnumOrdinalOutOfRangeRule implements Rule {

  @Override
  public String id() {
    return "RG002";
  }

  @Override
  public String title() {
    return "ENUM_ORDINAL_OUT_OF_RANGE";
  }

  @Override
  public Severity severity() {
    return Severity.ERROR;
  }

  @Override
  public String description() {
    return "Column holds an enum ordinal outside [0, constants.size() - 1].";
  }

  @Override
  public boolean appliesTo(ColumnMapping column, RuleContext context) {
    return column.javaKind() == JavaKind.ENUM
        && !column.hasConverter()
        && column.enumMapping() != null
        && column.enumMapping().style() == EnumStyle.ORDINAL;
  }

  @Override
  public String checkTypeCompatibility(ColumnMapping column, ColumnMetadata dbColumn) {
    return checkTypeCompatibility(column, dbColumn, RuleContext.defaults());
  }

  @Override
  public String checkTypeCompatibility(
      ColumnMapping column, ColumnMetadata dbColumn, RuleContext context) {
    if (!context.dialect().isNumericType(dbColumn)) {
      return "Column "
          + dbColumn.name()
          + " has non-numeric database type '"
          + dbColumn.dataType()
          + "' but is mapped as EnumType.ORDINAL; skipping RG002.";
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
    var fragment =
        dialect.enumOrdinalOutOfRangePredicate(quotedCol, column.enumMapping().constants().size());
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
    int maxValid = Math.max(0, column.enumMapping().constants().size() - 1);
    return "Column '"
        + column.column()
        + "' on "
        + entity.entityName()
        + " contains ordinal "
        + observedValue
        + " outside valid range [0, "
        + maxValid
        + "].";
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
        + " = 0 WHERE "
        + quotedCol
        + " < 0 OR "
        + quotedCol
        + " >= "
        + column.enumMapping().constants().size()
        + ";";
  }

  @Override
  public String hint(EntityMapping entity, ColumnMapping column) {
    return "Update the ordinal to a valid index in "
        + column.enumMapping().constants()
        + " or consider migrating to @Enumerated(EnumType.STRING).";
  }
}
