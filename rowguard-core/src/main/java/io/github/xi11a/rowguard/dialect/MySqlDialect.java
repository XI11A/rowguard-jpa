package io.github.xi11a.rowguard.dialect;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

/** {@link DbDialect} implementation for MySQL 8.x+. */
public final class MySqlDialect extends AbstractMySqlFamilyDialect {

  /** Singleton {@link MySqlDialect} instance. */
  public static final MySqlDialect INSTANCE = new MySqlDialect();

  private static final String HIBERNATE_DIALECT = "org.hibernate.dialect.MySQLDialect";

  /** Creates a {@link MySqlDialect}. */
  public MySqlDialect() {}

  @Override
  public DialectId id() {
    return DialectId.MYSQL;
  }

  @Override
  public String displayName() {
    return "MySQL";
  }

  @Override
  public String hibernateDialectClassName() {
    return HIBERNATE_DIALECT;
  }

  @Override
  public void configureReadOnlySession(Connection connection, int statementTimeoutSeconds)
      throws SQLException {
    long timeoutMs = Math.multiplyExact((long) statementTimeoutSeconds, 1000L);
    connection.setReadOnly(true);
    connection.setAutoCommit(false);
    try (Statement stmt = connection.createStatement()) {
      stmt.execute("SET TRANSACTION READ ONLY");
      stmt.execute("SET SESSION MAX_EXECUTION_TIME = " + timeoutMs);
    }
  }
}
