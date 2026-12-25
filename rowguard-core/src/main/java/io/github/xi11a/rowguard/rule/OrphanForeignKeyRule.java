package io.github.xi11a.rowguard.rule;

import io.github.xi11a.rowguard.model.ColumnMapping;
import io.github.xi11a.rowguard.model.EntityMapping;
import io.github.xi11a.rowguard.model.ForeignKeyTarget;
import io.github.xi11a.rowguard.model.Severity;
import io.github.xi11a.rowguard.sql.SchemaIntrospector.ColumnMetadata;
import io.github.xi11a.rowguard.sql.SqlIdentifier;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Rule {@code RG010}: opt-in check for non-null {@code @ManyToOne} or {@code @OneToOne} foreign key
 * column values whose referenced parent row does not exist in the target table.
 */
public final class OrphanForeignKeyRule implements Rule {

  private static final Set<String> TEXT_DATA_TYPES =
      Set.of("character varying", "varchar", "character", "char", "text", "bpchar");

  private static final Set<String> TEXT_UDT_NAMES = Set.of("varchar", "bpchar", "text", "char");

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
   * directly in PostgreSQL.
   *
   * @param column mapped association column
   * @param sourceDbColumn source column metadata from {@code information_schema.columns}
   * @param targetDbColumn referenced target column metadata from {@code information_schema.columns}
   * @return {@code null} if compatible, or a skip reason for a {@code TYPE_MISMATCH} notice
   */
  public String checkTargetCompatibility(
      ColumnMapping column, ColumnMetadata sourceDbColumn, ColumnMetadata targetDbColumn) {
    Objects.requireNonNull(column, "column must not be null");
    Objects.requireNonNull(sourceDbColumn, "sourceDbColumn must not be null");
    Objects.requireNonNull(targetDbColumn, "targetDbColumn must not be null");

    if (areTypesComparable(sourceDbColumn, targetDbColumn)) {
      return null;
    }

    ForeignKeyTarget target = column.foreignKeyTarget();
    String targetName =
        target == null ? targetDbColumn.name() : target.targetTable() + "." + targetDbColumn.name();
    return "Foreign key column '"
        + sourceDbColumn.name()
        + "' ("
        + sourceDbColumn.dataType()
        + ") is not type-compatible with target column '"
        + targetName
        + "' ("
        + targetDbColumn.dataType()
        + "); skipping RG010.";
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
    String qSourceTable = SqlIdentifier.qualifiedTable(schema, table);
    String qSourceCol = qSourceTable + "." + SqlIdentifier.quote(dbColumnName);
    String qTargetTable = SqlIdentifier.qualifiedTable(targetSchema, targetTable);
    String qTargetCol = "rg_ref." + SqlIdentifier.quote(targetDbColumnName);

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
        schema, table, entity.idColumns(), qSourceCol + "::text", predicate, java.util.List.of());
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

  private static boolean areTypesComparable(ColumnMetadata source, ColumnMetadata target) {
    if (source.isNumeric() && target.isNumeric()) {
      return true;
    }
    if (isUuid(source) || isUuid(target)) {
      return isUuid(source) && isUuid(target);
    }
    if (isText(source) && isText(target)) {
      return true;
    }
    String srcUdt = normalize(source.udtName());
    String tgtUdt = normalize(target.udtName());
    if (!srcUdt.isEmpty() && srcUdt.equals(tgtUdt)) {
      return true;
    }
    String srcDt = normalize(source.dataType());
    String tgtDt = normalize(target.dataType());
    return !srcDt.isEmpty() && srcDt.equals(tgtDt);
  }

  private static boolean isUuid(ColumnMetadata col) {
    return "uuid".equals(normalize(col.udtName())) || "uuid".equals(normalize(col.dataType()));
  }

  private static boolean isText(ColumnMetadata col) {
    return TEXT_DATA_TYPES.contains(normalize(col.dataType()))
        || TEXT_UDT_NAMES.contains(normalize(col.udtName()));
  }

  private static String normalize(String value) {
    return value == null ? "" : value.toLowerCase(Locale.ROOT);
  }
}
