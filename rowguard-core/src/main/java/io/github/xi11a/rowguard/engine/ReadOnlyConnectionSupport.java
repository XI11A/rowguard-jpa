package io.github.xi11a.rowguard.engine;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Objects;
import javax.sql.DataSource;

/**
 * Manages read-only JDBC sessions against PostgreSQL, enforcing {@code setReadOnly(true)}, {@code
 * setAutoCommit(false)}, {@code SET TRANSACTION READ ONLY}, {@code statement_timeout}, and {@code
 * rollback()} on exit (never committing).
 */
public final class ReadOnlyConnectionSupport {

  private ReadOnlyConnectionSupport() {}

  /** Functional callback executed inside a read-only PostgreSQL transaction. */
  @FunctionalInterface
  public interface ReadOnlyWork<T> {
    /**
     * Executes work against {@code connection}.
     *
     * @param connection read-only connection
     * @return result
     * @throws SQLException on database error
     */
    T execute(Connection connection) throws SQLException;
  }

  /**
   * Opens a connection from {@code dataSource}, configures it as strictly read-only with a local
   * statement timeout, invokes {@code work}, and always rolls back before closing.
   *
   * @param dataSource target PostgreSQL data source
   * @param statementTimeoutSeconds positive statement timeout in seconds
   * @param work work to execute inside the read-only transaction
   * @param <T> return type
   * @return value produced by {@code work}
   * @throws SQLException on JDBC failure
   */
  public static <T> T inReadOnlyTransaction(
      DataSource dataSource, int statementTimeoutSeconds, ReadOnlyWork<T> work)
      throws SQLException {
    Objects.requireNonNull(dataSource, "dataSource must not be null");
    Objects.requireNonNull(work, "work must not be null");
    if (statementTimeoutSeconds <= 0) {
      throw new IllegalArgumentException("statementTimeoutSeconds must be positive");
    }

    long timeoutMs = Math.multiplyExact((long) statementTimeoutSeconds, 1000L);
    try (Connection conn = dataSource.getConnection()) {
      conn.setReadOnly(true);
      conn.setAutoCommit(false);
      try (Statement stmt = conn.createStatement()) {
        stmt.execute("SET TRANSACTION READ ONLY");
        stmt.execute("SET LOCAL statement_timeout = " + timeoutMs);
      }
      try {
        return work.execute(conn);
      } finally {
        try {
          conn.rollback();
        } catch (SQLException rollbackError) {
          // Preserve primary exception or surface rollback error if normal completion.
        }
      }
    }
  }
}
