package io.github.xi11a.rowguard.model;

/** Severity of a rule and its findings. */
public enum Severity {
  /** Mapping mismatch that will crash or fail entity loading in Hibernate. */
  ERROR,
  /** Mapping mismatch that indicates invalid or truncated data. */
  WARNING;

  /**
   * Returns {@code true} if this severity is at least as severe as {@code threshold}.
   *
   * @param threshold minimum severity threshold
   * @return {@code true} if this severity meets or exceeds {@code threshold}
   */
  public boolean isAtLeast(Severity threshold) {
    if (threshold == null) {
      return false;
    }
    if (threshold == ERROR) {
      return this == ERROR;
    }
    return true;
  }
}
