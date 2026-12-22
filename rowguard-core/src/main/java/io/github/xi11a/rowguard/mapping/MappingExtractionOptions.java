package io.github.xi11a.rowguard.mapping;

import java.util.Map;
import java.util.Objects;

/**
 * Configuration options controlling offline JPA/Hibernate metadata extraction.
 *
 * @param namingStrategy physical naming strategy ({@code spring}, {@code jpa}, or custom FQCN)
 * @param defaultSchema default schema used when an entity does not specify one
 * @param hibernateProperties additional Hibernate bootstrap properties
 */
public record MappingExtractionOptions(
    NamingStrategyOption namingStrategy,
    String defaultSchema,
    Map<String, String> hibernateProperties) {

  /** Validates and defensively copies options. */
  public MappingExtractionOptions {
    Objects.requireNonNull(namingStrategy, "namingStrategy must not be null");
    hibernateProperties = hibernateProperties == null ? Map.of() : Map.copyOf(hibernateProperties);
  }

  /** Returns default extraction options ({@code spring} naming strategy, schema {@code public}). */
  public static MappingExtractionOptions defaults() {
    return new MappingExtractionOptions(NamingStrategyOption.spring(), "public", Map.of());
  }
}
