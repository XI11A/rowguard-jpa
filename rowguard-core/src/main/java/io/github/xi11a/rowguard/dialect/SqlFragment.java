package io.github.xi11a.rowguard.dialect;

import io.github.xi11a.rowguard.rule.SqlParam;
import java.util.List;
import java.util.Objects;

/**
 * Dialect-generated SQL predicate or expression paired with its JDBC bind parameters.
 *
 * @param sql parameterized SQL fragment
 * @param params ordered bind parameters matching placeholders in {@code sql}
 */
public record SqlFragment(String sql, List<SqlParam> params) {

  /** Validates and defensively copies {@code params}. */
  public SqlFragment {
    Objects.requireNonNull(sql, "sql must not be null");
    params = params == null ? List.of() : List.copyOf(params);
  }
}
