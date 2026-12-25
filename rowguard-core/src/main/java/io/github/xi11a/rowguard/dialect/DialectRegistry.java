package io.github.xi11a.rowguard.dialect;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.util.Locale;
import java.util.Objects;

/**
 * Resolves the appropriate {@link DbDialect} from JDBC connection metadata, URLs, or dialect IDs.
 */
public final class DialectRegistry {

  private DialectRegistry() {}

  /**
   * Resolves a {@link DbDialect} from an open JDBC {@link Connection}'s {@link DatabaseMetaData}.
   *
   * @param connection open JDBC connection
   * @return matching {@link DbDialect}
   * @throws SQLException if reading database metadata fails
   */
  public static DbDialect forConnection(Connection connection) throws SQLException {
    Objects.requireNonNull(connection, "connection must not be null");
    DatabaseMetaData meta = connection.getMetaData();
    String product = meta == null ? null : meta.getDatabaseProductName();
    return forDatabaseProductName(product);
  }

  /**
   * Resolves a {@link DbDialect} from a JDBC {@code DatabaseProductName}.
   *
   * @param productName product name (e.g. {@code "PostgreSQL"})
   * @return matching {@link DbDialect}
   */
  public static DbDialect forDatabaseProductName(String productName) {
    if (productName == null || productName.isBlank()) {
      return PostgresDialect.INSTANCE;
    }
    String lower = productName.toLowerCase(Locale.ROOT);
    if (lower.contains("postgres")) {
      return PostgresDialect.INSTANCE;
    }
    if (lower.contains("mariadb")) {
      return MariaDbDialect.INSTANCE;
    }
    if (lower.contains("mysql")) {
      return MySqlDialect.INSTANCE;
    }
    throw new UnsupportedOperationException("Unsupported database product: " + productName);
  }

  /**
   * Resolves a {@link DbDialect} from a JDBC URL prefix.
   *
   * @param jdbcUrl JDBC connection URL
   * @return matching {@link DbDialect}
   */
  public static DbDialect forJdbcUrl(String jdbcUrl) {
    if (jdbcUrl == null || jdbcUrl.isBlank()) {
      throw new IllegalArgumentException("JDBC URL must not be blank");
    }
    String lower = jdbcUrl.trim().toLowerCase(Locale.ROOT);
    if (lower.startsWith("jdbc:postgresql:")) {
      return PostgresDialect.INSTANCE;
    }
    if (lower.startsWith("jdbc:mariadb:")) {
      return MariaDbDialect.INSTANCE;
    }
    if (lower.startsWith("jdbc:mysql:")) {
      return MySqlDialect.INSTANCE;
    }
    throw new UnsupportedOperationException(
        "Unsupported JDBC URL dialect (expected jdbc:postgresql:, jdbc:mysql:, or jdbc:mariadb:).");
  }

  /**
   * Returns the registered {@link DbDialect} for {@code id}.
   *
   * @param id dialect identifier
   * @return dialect instance
   */
  public static DbDialect forId(DialectId id) {
    Objects.requireNonNull(id, "id must not be null");
    return switch (id) {
      case POSTGRESQL -> PostgresDialect.INSTANCE;
      case MYSQL -> MySqlDialect.INSTANCE;
      case MARIADB -> MariaDbDialect.INSTANCE;
    };
  }
}
