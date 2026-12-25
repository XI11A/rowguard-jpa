package io.github.xi11a.rowguard.dialect;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

/** {@link DbDialect} implementation for MariaDB 10.6+ / 11.x. */
public final class MariaDbDialect extends AbstractMySqlFamilyDialect {

  /** Singleton {@link MariaDbDialect} instance. */
  public static final MariaDbDialect INSTANCE = new MariaDbDialect();

  private static final String HIBERNATE_DIALECT = "org.hibernate.dialect.MariaDBDialect";

  /** Creates a {@link MariaDbDialect}. */
  public MariaDbDialect() {}

  @Override
  public DialectId id() {
    return DialectId.MARIADB;
  }

  @Override
  public String displayName() {
    return "MariaDB";
  }

  @Override
  public String hibernateDialectClassName() {
    return HIBERNATE_DIALECT;
  }

  @Override
  public void configureReadOnlySession(Connection connection, int statementTimeoutSeconds)
      throws SQLException {
    connection.setReadOnly(true);
    connection.setAutoCommit(false);
    try (Statement stmt = connection.createStatement()) {
      stmt.execute("SET TRANSACTION READ ONLY");
      stmt.execute("SET SESSION max_statement_time = " + statementTimeoutSeconds);
    }
  }
}
