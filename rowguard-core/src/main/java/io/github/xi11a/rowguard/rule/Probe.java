package io.github.xi11a.rowguard.rule;

import io.github.xi11a.rowguard.dialect.DbDialect;
import io.github.xi11a.rowguard.dialect.PostgresDialect;
import io.github.xi11a.rowguard.dialect.SqlFragment;
import io.github.xi11a.rowguard.sql.SqlGuard;
import java.time.Instant;
import java.util.ArrayList;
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
   * Builds a {@link Probe} using {@link PostgresDialect#INSTANCE} identifier quoting and {@link
   * SqlGuard}-checked {@code SELECT} queries.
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
    return of(
        PostgresDialect.INSTANCE,
        schema,
        table,
        idColumns,
        selectValueExpr,
        wherePredicate,
        predicateParams);
  }

  /**
   * Builds a {@link Probe} using dialect-specific identifier quoting and {@link SqlGuard}-checked
   * {@code SELECT} queries.
   *
   * @param dialect active database SQL dialect
   * @param schema verified schema name
   * @param table verified table name
   * @param idColumns verified primary key column names
   * @param selectValueExpr SQL expression for the observed value, or {@code null} for NULL checks
   * @param wherePredicate parameterized {@code WHERE} predicate
   * @param predicateParams bind parameters matching placeholders in {@code wherePredicate}
   * @return constructed {@link Probe}
   */
  public static Probe of(
      DbDialect dialect,
      String schema,
      String table,
      List<String> idColumns,
      String selectValueExpr,
      String wherePredicate,
      List<SqlParam> predicateParams) {
    Objects.requireNonNull(dialect, "dialect must not be null");
    Objects.requireNonNull(schema, "schema must not be null");
    Objects.requireNonNull(table, "table must not be null");
    Objects.requireNonNull(wherePredicate, "wherePredicate must not be null");

    String qualifiedTable = dialect.qualifiedTable(schema, table);
    String countSql = "SELECT COUNT(*) FROM " + qualifiedTable + " WHERE " + wherePredicate;

    List<String> effectiveIds = idColumns == null ? List.of() : idColumns;
    StringBuilder selectList = new StringBuilder();
    for (int i = 0; i < effectiveIds.size(); i++) {
      if (i > 0) {
        selectList.append(", ");
      }
      selectList.append(dialect.quoteIdentifier(effectiveIds.get(i)));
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
                + effectiveIds.stream()
                    .map(dialect::quoteIdentifier)
                    .collect(Collectors.joining(", "));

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

  /**
   * Returns a copy of this {@link Probe} narrowed to rows where {@code watermarkColumn >=
   * changedSince} using {@link PostgresDialect#INSTANCE}.
   *
   * @param schema verified database schema
   * @param table verified database table
   * @param watermarkColumn verified temporal watermark column name
   * @param changedSince inclusive UTC cutoff instant
   * @return filtered {@link Probe} passing {@link SqlGuard}
   */
  public Probe withWatermark(
      String schema, String table, String watermarkColumn, Instant changedSince) {
    return withWatermark(PostgresDialect.INSTANCE, schema, table, watermarkColumn, changedSince);
  }

  /**
   * Returns a copy of this {@link Probe} narrowed to rows matching {@code
   * dialect.watermarkPredicate(...)}.
   *
   * @param dialect active database SQL dialect
   * @param schema verified database schema
   * @param table verified database table
   * @param watermarkColumn verified temporal watermark column name
   * @param changedSince inclusive UTC cutoff instant
   * @return filtered {@link Probe} passing {@link SqlGuard}
   */
  public Probe withWatermark(
      DbDialect dialect,
      String schema,
      String table,
      String watermarkColumn,
      Instant changedSince) {
    Objects.requireNonNull(dialect, "dialect must not be null");
    Objects.requireNonNull(schema, "schema must not be null");
    Objects.requireNonNull(table, "table must not be null");
    Objects.requireNonNull(watermarkColumn, "watermarkColumn must not be null");
    Objects.requireNonNull(changedSince, "changedSince must not be null");

    String qualifiedCol =
        dialect.qualifiedTable(schema, table) + "." + dialect.quoteIdentifier(watermarkColumn);
    SqlFragment watermark = dialect.watermarkPredicate(qualifiedCol, changedSince);

    String filteredCountSql = injectWatermarkPredicate(countSql, watermark.sql(), false);
    String filteredSampleSql = injectWatermarkPredicate(sampleSql, watermark.sql(), true);

    List<SqlParam> updatedParams =
        new ArrayList<>(predicateParams.size() + watermark.params().size());
    updatedParams.addAll(predicateParams);
    updatedParams.addAll(watermark.params());

    return new Probe(
        filteredCountSql, filteredSampleSql, updatedParams, idColumns, observeColumnValue);
  }

  private static String injectWatermarkPredicate(
      String sql, String watermarkFilter, boolean expectLimit) {
    int whereIdx = findTopLevelKeyword(sql, " WHERE ", 0);
    if (whereIdx < 0) {
      throw new IllegalStateException("Probe SQL does not contain a top-level WHERE clause");
    }
    int predicateStart = whereIdx + " WHERE ".length();
    int predicateEnd = sql.length();
    if (expectLimit) {
      int orderIdx = findTopLevelKeyword(sql, " ORDER BY ", predicateStart);
      int limitIdx = findTopLevelKeyword(sql, " LIMIT ?", predicateStart);
      if (orderIdx >= 0) {
        predicateEnd = orderIdx;
      } else if (limitIdx >= 0) {
        predicateEnd = limitIdx;
      }
    }
    String existingPredicate = sql.substring(predicateStart, predicateEnd);
    return sql.substring(0, predicateStart)
        + "("
        + existingPredicate
        + ") AND "
        + watermarkFilter
        + sql.substring(predicateEnd);
  }

  private static int findTopLevelKeyword(String sql, String keyword, int startPos) {
    int depth = 0;
    boolean inSingle = false;
    boolean inDouble = false;
    boolean inBacktick = false;
    int len = sql.length();
    for (int i = 0; i < len; i++) {
      char c = sql.charAt(i);
      if (inSingle) {
        if (c == '\'') {
          if (i + 1 < len && sql.charAt(i + 1) == '\'') {
            i++;
          } else {
            inSingle = false;
          }
        }
        continue;
      }
      if (inDouble) {
        if (c == '"') {
          if (i + 1 < len && sql.charAt(i + 1) == '"') {
            i++;
          } else {
            inDouble = false;
          }
        }
        continue;
      }
      if (inBacktick) {
        if (c == '`') {
          if (i + 1 < len && sql.charAt(i + 1) == '`') {
            i++;
          } else {
            inBacktick = false;
          }
        }
        continue;
      }
      if (c == '\'') {
        inSingle = true;
      } else if (c == '"') {
        inDouble = true;
      } else if (c == '`') {
        inBacktick = true;
      } else if (c == '(') {
        depth++;
      } else if (c == ')') {
        depth = Math.max(0, depth - 1);
      } else if (depth == 0
          && i >= startPos
          && sql.regionMatches(true, i, keyword, 0, keyword.length())) {
        return i;
      }
    }
    return -1;
  }
}
