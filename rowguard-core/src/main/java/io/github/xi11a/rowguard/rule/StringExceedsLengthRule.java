package io.github.xi11a.rowguard.rule;

import io.github.xi11a.rowguard.model.ColumnMapping;
import io.github.xi11a.rowguard.model.EntityMapping;
import io.github.xi11a.rowguard.model.JavaKind;
import io.github.xi11a.rowguard.model.Severity;
import io.github.xi11a.rowguard.sql.SchemaIntrospector.ColumnMetadata;
import io.github.xi11a.rowguard.sql.SqlIdentifier;
import java.util.List;

/**
 * {@code RG005}: Detects string values whose character length exceeds the explicitly declared
 * {@code @Column(length = ...)} (or {@code 255} when {@code --assume-default-length} is enabled).
 */
public final class StringExceedsLengthRule implements Rule {

  /**
   * JPA default {@code @Column(length)} value used only when {@code --assume-default-length} is on.
   */
  public static final int DEFAULT_JPA_STRING_LENGTH = 255;

  @Override
  public String id() {
    return "RG005";
  }

  @Override
  public String title() {
    return "STRING_EXCEEDS_LENGTH";
  }

  @Override
  public Severity severity() {
    return Severity.WARNING;
  }

  @Override
  public String description() {
    return "String column value is longer than the declared @Column(length).";
  }

  @Override
  public boolean appliesTo(ColumnMapping column, RuleContext context) {
    return column.javaKind() == JavaKind.STRING
        && !column.hasConverter()
        && resolveEffectiveLength(column, context) != null;
  }

  @Override
  public String checkTypeCompatibility(ColumnMapping column, ColumnMetadata dbColumn) {
    if (dbColumn.isNumeric()) {
      return "Column "
          + dbColumn.name()
          + " has numeric database type '"
          + dbColumn.dataType()
          + "' but is mapped as String; skipping RG005.";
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
    Integer maxLength = resolveEffectiveLength(column, context);
    if (maxLength == null) {
      throw new IllegalStateException("RG005 cannot build probe without an effective length");
    }
    String quotedCol = SqlIdentifier.quote(dbColumnName);
    String predicate = "char_length(" + quotedCol + ") > ?";
    String selectPreview = "left(" + quotedCol + ", 80)";
    return Probe.of(
        schema,
        table,
        entity.idColumns(),
        selectPreview,
        predicate,
        List.of(SqlParam.ofInt(maxLength)));
  }

  @Override
  public String formatMessage(EntityMapping entity, ColumnMapping column, String observedValue) {
    Integer limit = column.lengthExplicit() ? column.declaredLength() : DEFAULT_JPA_STRING_LENGTH;
    return "Column '"
        + column.column()
        + "' on "
        + entity.entityName()
        + " exceeds mapped length "
        + limit
        + " (value preview: '"
        + observedValue
        + "').";
  }

  @Override
  public String suggestedSql(
      String schema,
      String table,
      String dbColumnName,
      ColumnMapping column,
      String observedValue) {
    Integer limit = column.lengthExplicit() ? column.declaredLength() : DEFAULT_JPA_STRING_LENGTH;
    String quotedCol = SqlIdentifier.quote(dbColumnName);
    return "ALTER TABLE "
        + SqlIdentifier.qualifiedTable(schema, table)
        + " ALTER COLUMN "
        + quotedCol
        + " TYPE varchar(<new_length>); -- or truncate rows exceeding "
        + limit
        + " chars";
  }

  @Override
  public String hint(EntityMapping entity, ColumnMapping column) {
    return "Increase @Column(length = ...) on '"
        + column.attributePath()
        + "' or trim oversized values in the database.";
  }

  /**
   * Resolves the length limit enforced by RG005 for {@code column} under {@code context}, or {@code
   * null} if RG005 does not apply.
   *
   * @param column mapped column
   * @param context rule evaluation context
   * @return effective max character length, or {@code null}
   */
  public static Integer resolveEffectiveLength(ColumnMapping column, RuleContext context) {
    if (column.lengthExplicit() && column.declaredLength() != null && column.declaredLength() > 0) {
      return column.declaredLength();
    }
    if (context != null && context.assumeDefaultLength()) {
      return DEFAULT_JPA_STRING_LENGTH;
    }
    return null;
  }
}
