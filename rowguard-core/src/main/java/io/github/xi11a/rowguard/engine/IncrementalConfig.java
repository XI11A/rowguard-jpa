package io.github.xi11a.rowguard.engine;

import io.github.xi11a.rowguard.model.EntityMapping;
import java.time.Instant;
import java.util.Map;

/**
 * Configuration for incremental scanning using a temporal watermark column.
 *
 * @param changedSince inclusive UTC cutoff instant, or {@code null} when scanning full tables
 * @param defaultWatermarkColumn default watermark column name across entities
 * @param tableWatermarkColumns per-entity or per-table watermark column overrides
 */
public record IncrementalConfig(
    Instant changedSince,
    String defaultWatermarkColumn,
    Map<String, String> tableWatermarkColumns) {

  /** Validates and defensively copies {@code tableWatermarkColumns}. */
  public IncrementalConfig {
    defaultWatermarkColumn =
        defaultWatermarkColumn == null || defaultWatermarkColumn.isBlank()
            ? null
            : defaultWatermarkColumn.trim();
    tableWatermarkColumns =
        tableWatermarkColumns == null ? Map.of() : Map.copyOf(tableWatermarkColumns);
  }

  /** Returns a disabled incremental configuration (full-table scan). */
  public static IncrementalConfig none() {
    return new IncrementalConfig(null, null, Map.of());
  }

  /** Returns {@code true} when incremental timestamp filtering is active. */
  public boolean enabled() {
    return changedSince != null;
  }

  /**
   * Resolves the watermark column name configured for {@code entity} in {@code schema}, or {@code
   * null} if none applies.
   *
   * @param entity entity mapping
   * @param schema effective database schema
   * @return configured watermark column name, or {@code null}
   */
  public String resolveWatermarkColumn(EntityMapping entity, String schema) {
    if (tableWatermarkColumns.containsKey(entity.entityName())) {
      return tableWatermarkColumns.get(entity.entityName());
    }
    if (tableWatermarkColumns.containsKey(entity.javaClass())) {
      return tableWatermarkColumns.get(entity.javaClass());
    }
    String qualified = schema + "." + entity.table();
    if (tableWatermarkColumns.containsKey(qualified)) {
      return tableWatermarkColumns.get(qualified);
    }
    if (tableWatermarkColumns.containsKey(entity.table())) {
      return tableWatermarkColumns.get(entity.table());
    }
    return defaultWatermarkColumn;
  }
}
