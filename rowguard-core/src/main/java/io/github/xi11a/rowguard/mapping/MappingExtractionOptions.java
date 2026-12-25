package io.github.xi11a.rowguard.mapping;

import java.util.Map;
import java.util.Objects;

/**
 * Configuration options controlling offline JPA/Hibernate metadata extraction.
 *
 * @param namingStrategy physical naming strategy ({@code spring}, {@code jpa}, or custom FQCN)
 * @param defaultSchema default schema used when an entity does not specify one
 * @param hibernateProperties additional Hibernate bootstrap properties
 * @param hibernateDialectClassName optional Hibernate {@code Dialect} FQCN override
 */
public record MappingExtractionOptions(
    NamingStrategyOption namingStrategy,
    String defaultSchema,
    Map<String, String> hibernateProperties,
    String hibernateDialectClassName) {

  /** Validates and defensively copies options. */
  public MappingExtractionOptions {
    Objects.requireNonNull(namingStrategy, "namingStrategy must not be null");
    hibernateProperties = hibernateProperties == null ? Map.of() : Map.copyOf(hibernateProperties);
    hibernateDialectClassName =
        hibernateDialectClassName == null || hibernateDialectClassName.isBlank()
            ? null
            : hibernateDialectClassName.trim();
  }

  /** Backward-compatible constructor defaulting to PostgreSQL Hibernate dialect. */
  public MappingExtractionOptions(
      NamingStrategyOption namingStrategy,
      String defaultSchema,
      Map<String, String> hibernateProperties) {
    this(namingStrategy, defaultSchema, hibernateProperties, null);
  }

  /** Returns default extraction options ({@code spring} naming strategy, schema {@code public}). */
  public static MappingExtractionOptions defaults() {
    return new MappingExtractionOptions(NamingStrategyOption.spring(), "public", Map.of(), null);
  }
}
