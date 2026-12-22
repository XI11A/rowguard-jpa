package io.github.xi11a.rowguard.rule;

import io.github.xi11a.rowguard.sql.SqlGuard;
import io.github.xi11a.rowguard.sql.SqlIdentifier;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Pushdown SQL probe consisting of a {@code COUNT(*)} statement, a sampled-row {@code SELECT}
 * statement, and typed JDBC bind parameters.
 *
 * @param countSql validated {@code SELECT COUNT(*)} query
 * @param sampleSql validated sampled-row {@code SELECT} query with {@code LIMIT ?}
 * @param predicateParams bind parameters for the {@code WHERE} predicate
 * @param idColumns ordered primary key column names projected in {@code sampleSql}
 * @param observeColumnValue {@code true} if {@code sampleSql} projects an {@code observed_value}
 *     column
 */
public record Probe(
    String countSql,
    String sampleSql,
    List<SqlParam> predicateParams,
    List<String> idColumns,
    boolean observeColumnValue) {

  /** Validates that both SQL queries pass {@link SqlGuard#check(String)}. */
  public Probe {
    countSql = SqlGuard.check(countSql);
    sampleSql = SqlGuard.check(sampleSql);
    predicateParams = predicateParams == null ? List.of() : List.copyOf(predicateParams);
    idColumns = idColumns == null ? List.of() : List.copyOf(idColumns);
  }

  /**
   * Builds a {@link Probe} using double-quoted identifiers and {@link SqlGuard}-checked {@code
   * SELECT} queries.
   *
   * @param schema verified schema name
   * @param table verified table name
   * @param idColumns verified primary key column names
   * @param selectValueExpr SQL expression for the observed value (e.g. {@code "status"::text}), or
   *     {@code null} for NULL checks
   * @param wherePredicate parameterized {@code WHERE} predicate
   * @param predicateParams bind parameters matching placeholders in {@code wherePredicate}
   * @return constructed {@link Probe}
   */
  public static Probe of(
      String schema,
      String table,
      List<String> idColumns,
      String selectValueExpr,
      String wherePredicate,
      List<SqlParam> predicateParams) {
    Objects.requireNonNull(schema, "schema must not be null");
    Objects.requireNonNull(table, "table must not be null");
    Objects.requireNonNull(wherePredicate, "wherePredicate must not be null");

    String qualifiedTable = SqlIdentifier.qualifiedTable(schema, table);
    String countSql = "SELECT COUNT(*) FROM " + qualifiedTable + " WHERE " + wherePredicate;

    List<String> effectiveIds = idColumns == null ? List.of() : idColumns;
    StringBuilder selectList = new StringBuilder();
    for (int i = 0; i < effectiveIds.size(); i++) {
      if (i > 0) {
        selectList.append(", ");
      }
      selectList.append(SqlIdentifier.quote(effectiveIds.get(i)));
    }
    boolean observeValue = selectValueExpr != null && !selectValueExpr.isBlank();
    if (observeValue) {
      if (!selectList.isEmpty()) {
        selectList.append(", ");
      }
      selectList.append(selectValueExpr).append(" AS observed_value");
    } else if (selectList.isEmpty()) {
      selectList.append("1");
    }

    String orderBy =
        effectiveIds.isEmpty()
            ? ""
            : " ORDER BY "
                + effectiveIds.stream().map(SqlIdentifier::quote).collect(Collectors.joining(", "));

    String sampleSql =
        "SELECT "
            + selectList
            + " FROM "
            + qualifiedTable
            + " WHERE "
            + wherePredicate
            + orderBy
            + " LIMIT ?";

    return new Probe(countSql, sampleSql, predicateParams, effectiveIds, observeValue);
  }
}
