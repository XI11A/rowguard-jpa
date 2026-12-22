package io.github.xi11a.rowguard.model;

import java.util.List;
import java.util.Objects;

/**
 * Neutral metadata describing a mapped entity table and its columns.
 *
 * @param entityName JPA entity name
 * @param javaClass fully qualified Java class name
 * @param schema database schema name, or {@code null} if unspecified
 * @param table physical table name
 * @param idColumns primary key column names used to identify rows
 * @param inheritance inheritance strategy of the hierarchy
 * @param columns mapped columns owned by this table
 */
public record EntityMapping(
    String entityName,
    String javaClass,
    String schema,
    String table,
    List<String> idColumns,
    InheritanceKind inheritance,
    List<ColumnMapping> columns) {

  /** Validates and defensively copies list fields. */
  public EntityMapping {
    Objects.requireNonNull(entityName, "entityName must not be null");
    Objects.requireNonNull(javaClass, "javaClass must not be null");
    Objects.requireNonNull(table, "table must not be null");
    Objects.requireNonNull(inheritance, "inheritance must not be null");
    idColumns = idColumns == null ? List.of() : List.copyOf(idColumns);
    columns = columns == null ? List.of() : List.copyOf(columns);
  }
}
