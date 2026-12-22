package io.github.xi11a.rowguard.sql;

/** Utility for quoting PostgreSQL identifiers safely. */
public final class SqlIdentifier {

  private SqlIdentifier() {}

  /**
   * Quotes a PostgreSQL identifier using double quotes and escapes embedded double quotes by
   * doubling them.
   *
   * @param identifier raw schema, table, or column identifier
   * @return safely double-quoted identifier
   */
  public static String quote(String identifier) {
    if (identifier == null || identifier.isBlank()) {
      throw new IllegalArgumentException("SQL identifier must not be blank");
    }
    if (identifier.indexOf('\0') >= 0) {
      throw new IllegalArgumentException("SQL identifier must not contain NUL bytes");
    }
    return '"' + identifier.replace("\"", "\"\"") + '"';
  }

  /**
   * Returns a safely double-quoted {@code "schema"."table"} reference.
   *
   * @param schema schema name
   * @param table table name
   * @return qualified, quoted table reference
   */
  public static String qualifiedTable(String schema, String table) {
    return quote(schema) + "." + quote(table);
  }
}
