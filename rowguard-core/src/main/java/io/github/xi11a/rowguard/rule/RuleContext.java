package io.github.xi11a.rowguard.rule;

import io.github.xi11a.rowguard.dialect.DbDialect;
import io.github.xi11a.rowguard.dialect.PostgresDialect;

/**
 * Scan-wide options visible to {@link Rule} implementations.
 *
 * @param assumeDefaultLength when {@code true}, string columns without an explicit length are
 *     checked against {@code 255}
 * @param maxFindingsPerRule maximum number of sample rows retrieved per rule per column
 * @param redactValues when {@code true}, observed values are replaced with {@code «redacted»}
 * @param dialect active database SQL dialect (defaults to {@link PostgresDialect#INSTANCE})
 */
public record RuleContext(
    boolean assumeDefaultLength, int maxFindingsPerRule, boolean redactValues, DbDialect dialect) {

  /** Defaults {@code dialect} to {@link PostgresDialect#INSTANCE} when omitted. */
  public RuleContext {
    dialect = dialect == null ? PostgresDialect.INSTANCE : dialect;
  }

  /** Backward-compatible constructor defaulting to {@link PostgresDialect#INSTANCE}. */
  public RuleContext(boolean assumeDefaultLength, int maxFindingsPerRule, boolean redactValues) {
    this(assumeDefaultLength, maxFindingsPerRule, redactValues, PostgresDialect.INSTANCE);
  }

  /** Returns default rule context options using {@link PostgresDialect#INSTANCE}. */
  public static RuleContext defaults() {
    return new RuleContext(false, 100, false, PostgresDialect.INSTANCE);
  }
}
