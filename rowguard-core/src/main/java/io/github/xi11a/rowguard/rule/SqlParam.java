package io.github.xi11a.rowguard.rule;

import java.math.BigDecimal;
import java.sql.Array;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;

/** Typed JDBC bind parameter for {@link Probe} queries. */
public sealed interface SqlParam {

  /**
   * Binds this parameter value at 1-based {@code index} on {@code statement}.
   *
   * @param connection active JDBC connection (used for JDBC array creation)
   * @param statement prepared statement being bound
   * @param index 1-based parameter index
   * @throws SQLException if binding fails
   */
  void bind(Connection connection, PreparedStatement statement, int index) throws SQLException;

  /** Creates an integer parameter. */
  static SqlParam ofInt(int value) {
    return new IntParam(value);
  }

  /** Creates a string parameter. */
  static SqlParam ofString(String value) {
    return new StringParam(value);
  }

  /** Creates a {@link BigDecimal} parameter for exact numeric bound checks. */
  static SqlParam ofBigDecimal(BigDecimal value) {
    return new BigDecimalParam(value);
  }

  /** Creates a UTC timestamp parameter from an {@link Instant}. */
  static SqlParam ofTimestamp(Instant value) {
    return new TimestampParam(value);
  }

  /** Creates a PostgreSQL {@code text[]} array parameter. */
  static SqlParam textArray(List<String> values) {
    return new TextArrayParam(values);
  }

  /** Integer JDBC parameter. */
  record IntParam(int value) implements SqlParam {
    @Override
    public void bind(Connection connection, PreparedStatement statement, int index)
        throws SQLException {
      statement.setInt(index, value);
    }
  }

  /** String JDBC parameter. */
  record StringParam(String value) implements SqlParam {
    @Override
    public void bind(Connection connection, PreparedStatement statement, int index)
        throws SQLException {
      statement.setString(index, value);
    }
  }

  /** Numeric {@link BigDecimal} JDBC parameter. */
  record BigDecimalParam(BigDecimal value) implements SqlParam {
    /** Validates that {@code value} is non-null. */
    public BigDecimalParam {
      Objects.requireNonNull(value, "value must not be null");
    }

    @Override
    public void bind(Connection connection, PreparedStatement statement, int index)
        throws SQLException {
      statement.setBigDecimal(index, value);
    }
  }

  /** UTC {@link Instant} JDBC parameter bound as {@link OffsetDateTime}. */
  record TimestampParam(Instant value) implements SqlParam {
    /** Validates that {@code value} is non-null. */
    public TimestampParam {
      Objects.requireNonNull(value, "value must not be null");
    }

    @Override
    public void bind(Connection connection, PreparedStatement statement, int index)
        throws SQLException {
      statement.setObject(index, OffsetDateTime.ofInstant(value, ZoneOffset.UTC));
    }
  }

  /** PostgreSQL {@code text[]} JDBC parameter. */
  record TextArrayParam(List<String> values) implements SqlParam {
    /** Defensively copies {@code values}. */
    public TextArrayParam {
      values = values == null ? List.of() : List.copyOf(values);
    }

    @Override
    public void bind(Connection connection, PreparedStatement statement, int index)
        throws SQLException {
      Array sqlArray = connection.createArrayOf("text", values.toArray(String[]::new));
      statement.setArray(index, sqlArray);
    }
  }
}
