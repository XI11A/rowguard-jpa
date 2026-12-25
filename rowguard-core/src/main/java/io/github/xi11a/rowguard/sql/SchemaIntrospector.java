package io.github.xi11a.rowguard.sql;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Validates mapped tables and columns against PostgreSQL {@code information_schema.columns} using
 * parameterized {@code SELECT} queries.
 */
public final class SchemaIntrospector {

  private static final String COLUMNS_QUERY =
      "SELECT column_name, data_type, udt_name "
          + "FROM information_schema.columns "
          + "WHERE table_schema = ? AND table_name = ? "
          + "ORDER BY ordinal_position";

  private static final Set<String> NUMERIC_DATA_TYPES =
      Set.of(
          "smallint",
          "integer",
          "bigint",
          "numeric",
          "decimal",
          "real",
          "double precision",
          "smallserial",
          "serial",
          "bigserial");

  private static final Set<String> NUMERIC_UDT_NAMES =
      Set.of("int2", "int4", "int8", "numeric", "float4", "float8");

  private static final Set<String> TEMPORAL_WATERMARK_DATA_TYPES =
      Set.of("timestamp without time zone", "timestamp with time zone", "date");

  private static final Set<String> TEMPORAL_WATERMARK_UDT_NAMES =
      Set.of("timestamp", "timestamptz", "date");

  /**
   * Metadata for a single column discovered in {@code information_schema.columns}.
   *
   * @param name exact column name in PostgreSQL
   * @param dataType PostgreSQL {@code data_type}
   * @param udtName PostgreSQL {@code udt_name}
   */
  public record ColumnMetadata(String name, String dataType, String udtName) {

    /** Returns {@code true} if the PostgreSQL column type is numeric. */
    public boolean isNumeric() {
      String dt = dataType == null ? "" : dataType.toLowerCase(Locale.ROOT);
      String udt = udtName == null ? "" : udtName.toLowerCase(Locale.ROOT);
      return NUMERIC_DATA_TYPES.contains(dt) || NUMERIC_UDT_NAMES.contains(udt);
    }

    /** Returns {@code true} if the PostgreSQL column is a user-defined (e.g. native enum) type. */
    public boolean isUserDefined() {
      return "user-defined".equalsIgnoreCase(dataType);
    }

    /**
     * Returns {@code true} if the PostgreSQL column type is a date or timestamp suitable for {@code
     * --changed-since} watermark filtering.
     */
    public boolean isTemporalWatermark() {
      String dt = dataType == null ? "" : dataType.toLowerCase(Locale.ROOT);
      String udt = udtName == null ? "" : udtName.toLowerCase(Locale.ROOT);
      return TEMPORAL_WATERMARK_DATA_TYPES.contains(dt)
          || TEMPORAL_WATERMARK_UDT_NAMES.contains(udt);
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

    String sql = SqlGuard.check(COLUMNS_QUERY);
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
