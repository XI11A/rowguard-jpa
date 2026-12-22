package io.github.xi11a.rowguard.mapping;

import java.util.Objects;

/**
 * Physical naming strategy configuration for mapping Java names to database identifiers.
 *
 * @param kind built-in strategy or {@link Kind#CUSTOM}
 * @param customClassName fully qualified class name when {@code kind == Kind.CUSTOM}, else {@code
 *     null}
 */
public record NamingStrategyOption(Kind kind, String customClassName) {

  /** Supported naming strategy presets. */
  public enum Kind {
    /** Spring Boot default ({@code CamelCaseToUnderscoresNamingStrategy}). */
    SPRING,
    /** JPA identity naming ({@code PhysicalNamingStrategyStandardImpl}). */
    JPA,
    /** Custom {@code PhysicalNamingStrategy} implementation class name. */
    CUSTOM
  }

  /** Validates invariants for custom strategy names. */
  public NamingStrategyOption {
    Objects.requireNonNull(kind, "kind must not be null");
    if (kind == Kind.CUSTOM && (customClassName == null || customClassName.isBlank())) {
      throw new IllegalArgumentException("customClassName must not be blank for CUSTOM strategy");
    }
  }

  /** Returns the default Spring snake_case naming strategy option. */
  public static NamingStrategyOption spring() {
    return new NamingStrategyOption(Kind.SPRING, null);
  }

  /** Returns the JPA identity naming strategy option. */
  public static NamingStrategyOption jpa() {
    return new NamingStrategyOption(Kind.JPA, null);
  }

  /**
   * Returns a custom physical naming strategy option.
   *
   * @param fqcn fully qualified class name implementing Hibernate {@code PhysicalNamingStrategy}
   * @return custom naming strategy option
   */
  public static NamingStrategyOption custom(String fqcn) {
    return new NamingStrategyOption(Kind.CUSTOM, fqcn);
  }

  /**
   * Parses a CLI/API naming strategy string ({@code "spring"}, {@code "jpa"}, or a class name).
   *
   * @param value option string, or {@code null}/blank for {@link #spring()}
   * @return parsed {@link NamingStrategyOption}
   */
  public static NamingStrategyOption parse(String value) {
    if (value == null || value.isBlank()) {
      return spring();
    }
    String trimmed = value.trim();
    if ("spring".equalsIgnoreCase(trimmed)) {
      return spring();
    }
    if ("jpa".equalsIgnoreCase(trimmed)) {
      return jpa();
    }
    return custom(trimmed);
  }
}
