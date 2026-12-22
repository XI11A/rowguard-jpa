package io.github.xi11a.rowguard.rule;

/**
 * Scan-wide options visible to {@link Rule} implementations.
 *
 * @param assumeDefaultLength when {@code true}, string columns without an explicit length are
 *     checked against {@code 255}
 * @param maxFindingsPerRule maximum number of sample rows retrieved per rule per column
 * @param redactValues when {@code true}, observed values are replaced with {@code «redacted»}
 */
public record RuleContext(
    boolean assumeDefaultLength, int maxFindingsPerRule, boolean redactValues) {

  /** Returns default rule context options. */
  public static RuleContext defaults() {
    return new RuleContext(false, 100, false);
  }
}
