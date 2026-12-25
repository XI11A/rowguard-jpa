package io.github.xi11a.rowguard.rule;

import io.github.xi11a.rowguard.model.ColumnMapping;
import io.github.xi11a.rowguard.model.EntityMapping;
import io.github.xi11a.rowguard.model.Severity;
import io.github.xi11a.rowguard.sql.SchemaIntrospector.ColumnMetadata;

/**
 * Contract for a single row-validation check pushed down into PostgreSQL as a {@code SELECT} probe.
 */
public interface Rule {

  /** Stable rule identifier such as {@code "RG001"}. */
  String id();

  /** Short human-readable title of the rule. */
  String title();

  /** Severity of findings emitted by this rule. */
  Severity severity();

  /** One-line description of what this rule detects. */
  String description();

  /**
   * Returns {@code true} if this rule is opt-in and excluded from default rule sets.
   *
   * @return {@code true} for opt-in rules, {@code false} for default rules
   */
  default boolean optIn() {
    return false;
  }

  /**
   * Returns {@code true} if this rule applies to {@code column} under {@code context}.
   *
   * @param column mapped column metadata
   * @param context rule evaluation context
   * @return {@code true} if a probe should be evaluated
   */
  boolean appliesTo(ColumnMapping column, RuleContext context);

  /**
   * Checks whether the actual database column type is compatible with this rule.
   *
   * @param column mapped column metadata
   * @param dbColumn database column metadata from {@code information_schema.columns}
   * @return {@code null} if compatible, or a skip reason message for a {@code TYPE_MISMATCH} notice
   */
  default String checkTypeCompatibility(ColumnMapping column, ColumnMetadata dbColumn) {
    return null;
  }

  /**
   * Checks whether the actual database column type is compatible with this rule under {@code
   * context}.
   *
   * @param column mapped column metadata
   * @param dbColumn database column metadata from {@code information_schema.columns}
   * @param context rule evaluation context
   * @return {@code null} if compatible, or a skip reason message for a {@code TYPE_MISMATCH} notice
   */
  default String checkTypeCompatibility(
      ColumnMapping column, ColumnMetadata dbColumn, RuleContext context) {
    return checkTypeCompatibility(column, dbColumn);
  }

  /**
   * Builds the pushdown SQL {@link Probe} for the verified {@code schema.table} and {@code column}.
   *
   * @param entity entity mapping
   * @param column column mapping
   * @param schema verified database schema
   * @param table verified database table
   * @param dbColumnName verified database column name
   * @param context rule evaluation context
   * @return SQL probe
   */
  Probe buildProbe(
      EntityMapping entity,
      ColumnMapping column,
      String schema,
      String table,
      String dbColumnName,
      RuleContext context);

  /**
   * Formats the human-readable finding message for a sampled bad row.
   *
   * @param entity entity mapping
   * @param column column mapping
   * @param observedValue truncated or redacted observed value, or {@code null}
   * @return finding message
   */
  String formatMessage(EntityMapping entity, ColumnMapping column, String observedValue);

  /**
   * Builds a text-only remediation SQL snippet (never executed by rowguard-jpa).
   *
   * @param schema verified schema
   * @param table verified table
   * @param dbColumnName verified column
   * @param column column mapping
   * @param observedValue truncated or redacted observed value, or {@code null}
   * @return suggested SQL text
   */
  String suggestedSql(
      String schema, String table, String dbColumnName, ColumnMapping column, String observedValue);

  /**
   * Returns an actionable hint explaining how to resolve the mismatch.
   *
   * @param entity entity mapping
   * @param column column mapping
   * @return remediation hint
   */
  String hint(EntityMapping entity, ColumnMapping column);
}
