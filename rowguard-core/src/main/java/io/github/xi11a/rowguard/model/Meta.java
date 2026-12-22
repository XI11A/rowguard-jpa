package io.github.xi11a.rowguard.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Metadata describing a completed scan (without hostnames or credentials).
 *
 * @param toolVersion rowguard-jpa version
 * @param startedAt scan start timestamp in UTC
 * @param finishedAt scan completion timestamp in UTC
 * @param durationMs elapsed scan duration in milliseconds
 * @param databaseProduct JDBC database product name
 * @param databaseVersion JDBC database product version
 * @param schema default target schema
 * @param entitiesScanned number of entities inspected
 * @param columnsScanned number of mapped columns inspected
 * @param rulesEnabled enabled rule IDs in execution order
 * @param valuesRedacted {@code true} when {@code --redact-values} was enabled
 */
public record Meta(
    String toolVersion,
    Instant startedAt,
    Instant finishedAt,
    long durationMs,
    String databaseProduct,
    String databaseVersion,
    String schema,
    int entitiesScanned,
    int columnsScanned,
    List<String> rulesEnabled,
    boolean valuesRedacted) {

  /** Validates required metadata fields and copies {@code rulesEnabled}. */
  public Meta {
    Objects.requireNonNull(toolVersion, "toolVersion must not be null");
    Objects.requireNonNull(startedAt, "startedAt must not be null");
    Objects.requireNonNull(finishedAt, "finishedAt must not be null");
    Objects.requireNonNull(databaseProduct, "databaseProduct must not be null");
    Objects.requireNonNull(databaseVersion, "databaseVersion must not be null");
    Objects.requireNonNull(schema, "schema must not be null");
    rulesEnabled = rulesEnabled == null ? List.of() : List.copyOf(rulesEnabled);
  }
}
