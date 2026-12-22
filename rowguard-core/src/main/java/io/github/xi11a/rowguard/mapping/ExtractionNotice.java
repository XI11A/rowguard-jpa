package io.github.xi11a.rowguard.mapping;

import java.util.Objects;

/**
 * Diagnostic notice emitted during JPA mapping extraction (for example, unsupported inheritance).
 *
 * @param level severity/category such as {@code "INFO"}, {@code "SKIPPED"}, or {@code "WARN"}
 * @param entity entity name or Java class name associated with the notice
 * @param code stable machine-readable reason code (for example {@code "UNSUPPORTED_INHERITANCE"})
 * @param message human-readable explanation
 */
public record ExtractionNotice(String level, String entity, String code, String message) {

  /** Validates required notice fields. */
  public ExtractionNotice {
    Objects.requireNonNull(level, "level must not be null");
    Objects.requireNonNull(entity, "entity must not be null");
    Objects.requireNonNull(code, "code must not be null");
    Objects.requireNonNull(message, "message must not be null");
  }
}
