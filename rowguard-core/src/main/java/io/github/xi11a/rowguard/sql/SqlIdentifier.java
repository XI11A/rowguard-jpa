package io.github.xi11a.rowguard.sql;

import io.github.xi11a.rowguard.dialect.PostgresDialect;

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
    return PostgresDialect.INSTANCE.quoteIdentifier(identifier);
  }

  /**
   * Returns a safely double-quoted {@code "schema"."table"} reference.
   *
   * @param schema schema name
   * @param table table name
   * @return qualified, quoted table reference
   */
  public static String qualifiedTable(String schema, String table) {
    return PostgresDialect.INSTANCE.qualifiedTable(schema, table);
  }
}
