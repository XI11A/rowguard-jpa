package io.github.xi11a.rowguard.model;

import java.util.Objects;

/**
 * Aggregated bad-row count for a single entity column and rule.
 *
 * @param entity JPA entity name
 * @param table database table name
 * @param column database column name
 * @param ruleId rule identifier
 * @param totalBadRows exact total number of matching bad rows returned by {@code COUNT(*)}
 * @param sampledRows number of sample rows captured in {@link ScanResult#findings()}
 */
public record ColumnSummary(
    String entity, String table, String column, String ruleId, long totalBadRows, int sampledRows) {

  /** Validates required summary fields. */
  public ColumnSummary {
    Objects.requireNonNull(entity, "entity must not be null");
    Objects.requireNonNull(table, "table must not be null");
    Objects.requireNonNull(column, "column must not be null");
    Objects.requireNonNull(ruleId, "ruleId must not be null");
  }
}
