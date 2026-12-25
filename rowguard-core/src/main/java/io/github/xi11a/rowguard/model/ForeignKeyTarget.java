package io.github.xi11a.rowguard.model;

import java.util.Objects;

/**
 * Neutral metadata describing the target entity table and column referenced by a single-column
 * {@code @ManyToOne} or {@code @OneToOne} association.
 *
 * @param targetEntity referenced JPA entity name
 * @param targetSchema referenced table schema, or {@code null} to fall back to the scan schema
 * @param targetTable referenced physical table name
 * @param targetColumn referenced physical column name on {@code targetTable}
 */
public record ForeignKeyTarget(
    String targetEntity, String targetSchema, String targetTable, String targetColumn) {

  /** Validates required target entity, table, and column fields. */
  public ForeignKeyTarget {
    Objects.requireNonNull(targetEntity, "targetEntity must not be null");
    Objects.requireNonNull(targetTable, "targetTable must not be null");
    Objects.requireNonNull(targetColumn, "targetColumn must not be null");
    if (targetEntity.isBlank()) {
      throw new IllegalArgumentException("targetEntity must not be blank");
    }
    if (targetTable.isBlank()) {
      throw new IllegalArgumentException("targetTable must not be blank");
    }
    if (targetColumn.isBlank()) {
      throw new IllegalArgumentException("targetColumn must not be blank");
    }
    targetSchema = targetSchema != null && targetSchema.isBlank() ? null : targetSchema;
  }
}
