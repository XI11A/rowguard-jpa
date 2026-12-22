package io.github.xi11a.rowguard.model;

import java.util.List;
import java.util.Objects;

/**
 * Complete result of a {@code rowguard-jpa} database scan.
 *
 * @param meta scan metadata
 * @param summaries per-column finding counts
 * @param findings sampled bad rows
 * @param notices informational and skip notices
 */
public record ScanResult(
    Meta meta, List<ColumnSummary> summaries, List<Finding> findings, List<Notice> notices) {

  /** Validates metadata and defensively copies result lists. */
  public ScanResult {
    Objects.requireNonNull(meta, "meta must not be null");
    summaries = summaries == null ? List.of() : List.copyOf(summaries);
    findings = findings == null ? List.of() : List.copyOf(findings);
    notices = notices == null ? List.of() : List.copyOf(notices);
  }

  /**
   * Returns {@code true} if any finding (or non-zero column summary) meets or exceeds {@code
   * threshold}.
   *
   * @param threshold minimum severity threshold, or {@code null} for always {@code false}
   * @return {@code true} when matching findings exist
   */
  public boolean hasFindingsAtOrAbove(Severity threshold) {
    if (threshold == null) {
      return false;
    }
    return findings.stream().anyMatch(f -> f.severity().isAtLeast(threshold));
  }
}
