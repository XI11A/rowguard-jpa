package io.github.xi11a.rowguard.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * A single sampled bad row reported by a {@code Rule}.
 *
 * @param ruleId rule identifier (for example {@code "RG001"})
 * @param severity rule severity
 * @param entity JPA entity name
 * @param schema database schema name
 * @param table database table name
 * @param column database column name
 * @param attribute logical attribute path on the entity
 * @param rowId map of primary key column names to values identifying the row
 * @param observedValue observed column value (truncated or redacted), or {@code null} for NULL
 *     checks
 * @param message human-readable description of the problem
 * @param suggestedSql text-only remediation SQL snippet (never executed by rowguard-jpa)
 * @param hint actionable guidance for resolving the mismatch
 */
public record Finding(
    String ruleId,
    Severity severity,
    String entity,
    String schema,
    String table,
    String column,
    String attribute,
    Map<String, Object> rowId,
    String observedValue,
    String message,
    String suggestedSql,
    String hint) {

  /** Validates required finding fields and copies {@code rowId} preserving order. */
  public Finding {
    Objects.requireNonNull(ruleId, "ruleId must not be null");
    Objects.requireNonNull(severity, "severity must not be null");
    Objects.requireNonNull(entity, "entity must not be null");
    Objects.requireNonNull(schema, "schema must not be null");
    Objects.requireNonNull(table, "table must not be null");
    Objects.requireNonNull(column, "column must not be null");
    Objects.requireNonNull(attribute, "attribute must not be null");
    Objects.requireNonNull(message, "message must not be null");
    rowId = rowId == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(rowId));
  }
}
