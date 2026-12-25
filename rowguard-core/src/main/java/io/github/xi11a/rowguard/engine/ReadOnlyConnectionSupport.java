package io.github.xi11a.rowguard.engine;

import io.github.xi11a.rowguard.dialect.DbDialect;
import io.github.xi11a.rowguard.dialect.DialectRegistry;
import io.github.xi11a.rowguard.dialect.PostgresDialect;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;
import javax.sql.DataSource;

/**
 * Manages read-only JDBC sessions, delegating dialect-specific read-only and timeout statements to
 * {@link DbDialect} and always calling {@code rollback()} on exit (never committing).
 */
public final class ReadOnlyConnectionSupport {

  private ReadOnlyConnectionSupport() {}

  /** Functional callback executed inside a read-only database transaction. */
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
   * Opens a connection from {@code dataSource} auto-detecting the {@link DbDialect} from connection
   * metadata (falling back to {@link PostgresDialect#INSTANCE}), configures read-only mode, invokes
   * {@code work}, and always rolls back before closing.
   */
  public static <T> T inReadOnlyTransaction(
      DataSource dataSource, int statementTimeoutSeconds, ReadOnlyWork<T> work)
      throws SQLException {
    return inReadOnlyTransaction(dataSource, null, statementTimeoutSeconds, work);
  }

  /**
   * Opens a connection from {@code dataSource}, configures it as strictly read-only via {@code
   * dialect} (or auto-detects from JDBC metadata when {@code dialect} is {@code null}), invokes
   * {@code work}, and always rolls back before closing.
   *
   * @param dataSource target data source
   * @param dialect active database dialect, or {@code null} to auto-detect from JDBC metadata
   * @param statementTimeoutSeconds positive statement timeout in seconds
   * @param work work to execute inside the read-only transaction
   * @param <T> return type
   * @return value produced by {@code work}
   * @throws SQLException on JDBC failure
   */
  public static <T> T inReadOnlyTransaction(
      DataSource dataSource, DbDialect dialect, int statementTimeoutSeconds, ReadOnlyWork<T> work)
      throws SQLException {
    Objects.requireNonNull(dataSource, "dataSource must not be null");
    Objects.requireNonNull(work, "work must not be null");
    if (statementTimeoutSeconds <= 0) {
      throw new IllegalArgumentException("statementTimeoutSeconds must be positive");
    }

    try (Connection conn = dataSource.getConnection()) {
      DbDialect effectiveDialect = dialect != null ? dialect : DialectRegistry.forConnection(conn);
      effectiveDialect.configureReadOnlySession(conn, statementTimeoutSeconds);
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
