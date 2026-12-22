package io.github.xi11a.rowguard.model;

import java.util.Objects;

/**
 * Informational, skip, or warning notice emitted during a scan.
 *
 * @param level {@code "INFO"}, {@code "SKIPPED"}, or {@code "WARN"}
 * @param entity entity name associated with the notice
 * @param code machine-readable reason code (for example {@code "MISSING_COLUMN"})
 * @param message human-readable explanation
 */
public record Notice(String level, String entity, String code, String message) {

  /** Validates required notice fields. */
  public Notice {
    Objects.requireNonNull(level, "level must not be null");
    Objects.requireNonNull(entity, "entity must not be null");
    Objects.requireNonNull(code, "code must not be null");
    Objects.requireNonNull(message, "message must not be null");
  }
}
