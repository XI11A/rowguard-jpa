package io.github.xi11a.rowguard.rule;

import io.github.xi11a.rowguard.model.ColumnMapping;
import io.github.xi11a.rowguard.model.EntityMapping;
import io.github.xi11a.rowguard.model.ForeignKeyTarget;
import io.github.xi11a.rowguard.model.Severity;
import io.github.xi11a.rowguard.sql.SchemaIntrospector.ColumnMetadata;
import io.github.xi11a.rowguard.sql.SqlIdentifier;
import java.util.Objects;

/**
 * Rule {@code RG010}: opt-in check for non-null {@code @ManyToOne} or {@code @OneToOne} foreign key
 * column values whose referenced parent row does not exist in the target table.
 */
public final class OrphanForeignKeyRule implements Rule {

  /** Creates an {@link OrphanForeignKeyRule}. */
  public OrphanForeignKeyRule() {}

  @Override
  public String id() {
    return "RG010";
  }

  @Override
  public String title() {
    return "ORPHAN_FOREIGN_KEY";
  }

  @Override
  public Severity severity() {
    return Severity.ERROR;
  }

  @Override
  public String description() {
    return "Non-null foreign key value references a missing parent row in the target table.";
  }

  @Override
  public boolean optIn() {
    return true;
  }

  @Override
  public boolean appliesTo(ColumnMapping column, RuleContext context) {
    return !column.hasConverter() && column.foreignKeyTarget() != null;
  }

  /**
   * Checks whether the source foreign key column and referenced target column can be compared
   * directly using {@link io.github.xi11a.rowguard.dialect.PostgresDialect#INSTANCE}.
   *
   * @param column mapped association column
   * @param sourceDbColumn source column metadata from {@code information_schema.columns}
   * @param targetDbColumn referenced target column metadata from {@code information_schema.columns}
   * @return {@code null} if compatible, or a skip reason for a {@code TYPE_MISMATCH} notice
   */
  public String checkTargetCompatibility(
      ColumnMapping column, ColumnMetadata sourceDbColumn, ColumnMetadata targetDbColumn) {
    return checkTargetCompatibility(column, sourceDbColumn, targetDbColumn, RuleContext.defaults());
  }

  /**
   * Checks whether the source foreign key column and referenced target column can be compared
   * directly under {@code context.dialect()}.
   *
   * @param column mapped association column
   * @param sourceDbColumn source column metadata from {@code information_schema.columns}
   * @param targetDbColumn referenced target column metadata from {@code information_schema.columns}
   * @param context rule evaluation context
   * @return {@code null} if compatible, or a skip reason for a {@code TYPE_MISMATCH} notice
   */
  public String checkTargetCompatibility(
      ColumnMapping column,
      ColumnMetadata sourceDbColumn,
      ColumnMetadata targetDbColumn,
      RuleContext context) {
    Objects.requireNonNull(column, "column must not be null");
    Objects.requireNonNull(sourceDbColumn, "sourceDbColumn must not be null");
    Objects.requireNonNull(targetDbColumn, "targetDbColumn must not be null");
    Objects.requireNonNull(context, "context must not be null");
    return context.dialect().checkForeignKeyCompatibility(column, sourceDbColumn, targetDbColumn);
  }

  @Override
  public Probe buildProbe(
      EntityMapping entity,
      ColumnMapping column,
      String schema,
      String table,
      String dbColumnName,
      RuleContext context) {
    ForeignKeyTarget target =
        Objects.requireNonNull(
            column.foreignKeyTarget(), "column.foreignKeyTarget() must not be null for RG010");
    String targetSchema =
        target.targetSchema() == null || target.targetSchema().isBlank()
            ? schema
            : target.targetSchema();
    return buildProbe(
        entity,
        column,
        schema,
        table,
        dbColumnName,
        targetSchema,
        target.targetTable(),
        target.targetColumn(),
        context);
  }

  /**
   * Builds a {@link Probe} using verified identifiers for both source and target tables.
   *
   * @param entity source entity mapping
   * @param column source foreign key column mapping
   * @param schema verified source schema
   * @param table verified source table
   * @param dbColumnName verified source foreign key column
   * @param targetSchema verified target schema
   * @param targetTable verified target table
   * @param targetDbColumnName verified target referenced column
   * @param context rule evaluation context
   * @return SQL probe
   */
  public Probe buildProbe(
      EntityMapping entity,
      ColumnMapping column,
      String schema,
      String table,
      String dbColumnName,
      String targetSchema,
      String targetTable,
      String targetDbColumnName,
      RuleContext context) {
    var dialect = context.dialect();
    String qSourceTable = dialect.qualifiedTable(schema, table);
    String qSourceCol = qSourceTable + "." + dialect.quoteIdentifier(dbColumnName);
    String qTargetTable = dialect.qualifiedTable(targetSchema, targetTable);
    String qTargetCol = "rg_ref." + dialect.quoteIdentifier(targetDbColumnName);

    String predicate =
        qSourceCol
            + " IS NOT NULL AND NOT EXISTS (SELECT 1 FROM "
            + qTargetTable
            + " AS rg_ref WHERE "
            + qTargetCol
            + " = "
            + qSourceCol
            + ")";

    return Probe.of(
        dialect,
        schema,
        table,
        entity.idColumns(),
        dialect.castAsTextExpr(qSourceCol),
        predicate,
        java.util.List.of());
  }

  @Override
  public String formatMessage(EntityMapping entity, ColumnMapping column, String observedValue) {
    ForeignKeyTarget target = column.foreignKeyTarget();
    String targetDesc =
        target == null
            ? "target entity"
            : target.targetEntity()
                + " ("
                + target.targetTable()
                + "."
                + target.targetColumn()
                + ")";
    return "Column '"
        + column.column()
        + "' on "
        + entity.entityName()
        + " ("
        + column.attributePath()
        + ") has orphan foreign key value "
        + observedValue
        + " with no matching row in "
        + targetDesc
        + ".";
  }

  @Override
  public String suggestedSql(
      String schema,
      String table,
      String dbColumnName,
      ColumnMapping column,
      String observedValue) {
    ForeignKeyTarget target = column.foreignKeyTarget();
    String qTable = SqlIdentifier.qualifiedTable(schema, table);
    String qCol = SqlIdentifier.quote(dbColumnName);
    if (target == null) {
      return "-- Verify or clean orphan foreign key values in " + qTable + "." + qCol + ";";
    }
    String targetSchema =
        target.targetSchema() == null || target.targetSchema().isBlank()
            ? schema
            : target.targetSchema();
    String qTarget = SqlIdentifier.qualifiedTable(targetSchema, target.targetTable());
    String qTargetCol = SqlIdentifier.quote(target.targetColumn());
    return "-- Either restore the missing parent row in "
        + qTarget
        + "("
        + qTargetCol
        + "), or inspect orphan rows via: SELECT * FROM "
        + qTable
        + " WHERE "
        + qCol
        + " IS NOT NULL AND NOT EXISTS (SELECT 1 FROM "
        + qTarget
        + " AS rg_ref WHERE rg_ref."
        + qTargetCol
        + " = "
        + qTable
        + "."
        + qCol
        + ");";
  }

  @Override
  public String hint(EntityMapping entity, ColumnMapping column) {
    return "Ensure every non-null foreign key points to an existing parent row or add a database FOREIGN KEY constraint (and @NotFound only if missing parents are intentional).";
  }
}
