package io.github.xi11a.rowguard.rule;

import io.github.xi11a.rowguard.model.ColumnMapping;
import io.github.xi11a.rowguard.model.EntityMapping;
import io.github.xi11a.rowguard.model.Severity;
import io.github.xi11a.rowguard.sql.SqlIdentifier;
import java.util.List;

/**
 * {@code RG004}: Detects {@code NULL} values in columns mapped as non-nullable
 * ({@code @Column(nullable = false)} or {@code @Basic(optional = false)} or
 * {@code @ManyToOne(optional = false)}) on non-primitive fields, excluding subclass columns in
 * {@code SINGLE_TABLE} inheritance.
 */
public final class NullInNonNullableRule implements Rule {

  @Override
  public String id() {
    return "RG004";
  }

  @Override
  public String title() {
    return "NULL_IN_NON_NULLABLE";
  }

  @Override
  public Severity severity() {
    return Severity.WARNING;
  }

  @Override
  public String description() {
    return "Column contains NULL although the mapping declares it non-nullable.";
  }

  @Override
  public boolean appliesTo(ColumnMapping column, RuleContext context) {
    // De-duplication: RG003 already covers primitive fields.
    return !column.declaredNullable()
        && !column.javaPrimitive()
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
        + " is NULL, although mapping '"
        + column.attributePath()
        + "' is declared non-nullable.";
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
        + " = <replacement_value> WHERE "
        + quotedCol
        + " IS NULL;";
  }

  @Override
  public String hint(EntityMapping entity, ColumnMapping column) {
    return "Backfill NULL rows and add a NOT NULL constraint, or mark '"
        + column.attributePath()
        + "' nullable in the mapping.";
  }
}
