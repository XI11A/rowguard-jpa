package io.github.xi11a.rowguard.sql;

import io.github.xi11a.rowguard.dialect.DbDialect;
import io.github.xi11a.rowguard.dialect.PostgresDialect;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Validates mapped tables and columns against {@code information_schema.columns} using
 * parameterized {@code SELECT} queries.
 */
public final class SchemaIntrospector {

  private final DbDialect dialect;

  /** Creates a {@link SchemaIntrospector} using {@link PostgresDialect#INSTANCE}. */
  public SchemaIntrospector() {
    this(PostgresDialect.INSTANCE);
  }

  /**
   * Creates a {@link SchemaIntrospector} for {@code dialect}.
   *
   * @param dialect active database SQL dialect
   */
  public SchemaIntrospector(DbDialect dialect) {
    this.dialect = Objects.requireNonNull(dialect, "dialect must not be null");
  }

  /**
   * Metadata for a single column discovered in {@code information_schema.columns}.
   *
   * @param name exact column name in the database
   * @param dataType database {@code data_type}
   * @param udtName database {@code udt_name} (or extended type metadata)
   */
  public record ColumnMetadata(String name, String dataType, String udtName) {

    /** Returns {@code true} if the column type is numeric under PostgreSQL rules. */
    public boolean isNumeric() {
      return PostgresDialect.INSTANCE.isNumericType(this);
    }

    /** Returns {@code true} if the column is a user-defined (e.g. native enum) type. */
    public boolean isUserDefined() {
      return PostgresDialect.INSTANCE.isUserDefinedEnumType(this);
    }

    /**
     * Returns {@code true} if the column type is a date or timestamp suitable for {@code
     * --changed-since} watermark filtering.
     */
    public boolean isTemporalWatermark() {
      return PostgresDialect.INSTANCE.isTemporalWatermarkType(this);
    }
  }

  /**
   * Verified column catalog for a single database table.
   *
   * @param schema verified schema name
   * @param table verified table name
   * @param columns map of exact column names to metadata
   */
  public record TableMetadata(String schema, String table, Map<String, ColumnMetadata> columns) {

    /** Defensively copies {@code columns}. */
    public TableMetadata {
      Objects.requireNonNull(schema, "schema must not be null");
      Objects.requireNonNull(table, "table must not be null");
      columns =
          columns == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(columns));
    }

    /**
     * Returns {@code true} if the table exists with at least one column in {@code
     * information_schema}.
     */
    public boolean exists() {
      return !columns.isEmpty();
    }

    /**
     * Looks up a column by exact name, falling back to lowercase if PostgreSQL folded an unquoted
     * identifier.
     *
     * @param mappedColumn mapped column name
     * @return verified {@link ColumnMetadata}, or {@code null} if missing
     */
    public ColumnMetadata findColumn(String mappedColumn) {
      if (mappedColumn == null) {
        return null;
      }
      ColumnMetadata exact = columns.get(mappedColumn);
      if (exact != null) {
        return exact;
      }
      return columns.get(mappedColumn.toLowerCase(Locale.ROOT));
    }
  }

  /**
   * Reads column metadata for {@code schema.table} from {@code information_schema.columns}.
   *
   * @param connection active read-only JDBC connection
   * @param schema target schema name
   * @param table target table name
   * @return discovered {@link TableMetadata}
   * @throws SQLException if querying {@code information_schema.columns} fails
   */
  public TableMetadata inspectTable(Connection connection, String schema, String table)
      throws SQLException {
    Objects.requireNonNull(connection, "connection must not be null");
    Objects.requireNonNull(schema, "schema must not be null");
    Objects.requireNonNull(table, "table must not be null");

    String sql = SqlGuard.check(dialect.informationSchemaColumnsQuery());
    Map<String, ColumnMetadata> cols = new LinkedHashMap<>();
    try (PreparedStatement stmt = connection.prepareStatement(sql)) {
      stmt.setString(1, schema);
      stmt.setString(2, table);
      try (ResultSet rs = stmt.executeQuery()) {
        while (rs.next()) {
          String colName = rs.getString("column_name");
          String dataType = rs.getString("data_type");
          String udtName = rs.getString("udt_name");
          cols.put(colName, new ColumnMetadata(colName, dataType, udtName));
        }
      }
    }
    return new TableMetadata(schema, table, cols);
  }
}
