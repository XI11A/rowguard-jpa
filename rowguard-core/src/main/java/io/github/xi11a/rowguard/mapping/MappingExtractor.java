package io.github.xi11a.rowguard.mapping;

import java.util.Collection;

/**
 * Extracts a neutral mapping model from compiled JPA entity classes without opening a database
 * connection.
 *
 * <p>Implementations isolate ORM-specific metadata APIs behind this boundary so the rest of {@code
 * rowguard-core} never depends on Hibernate types.
 */
public interface MappingExtractor {

  /**
   * Extracts neutral entity and column mappings from the given managed JPA classes.
   *
   * @param managedClasses entity, mapped superclass, embeddable, and converter classes
   * @param options extraction options
   * @return extracted mappings and any mapping-level notices
   */
  ExtractionResult extract(Collection<Class<?>> managedClasses, MappingExtractionOptions options);

  /**
   * Extracts neutral mappings using {@link MappingExtractionOptions#defaults()}.
   *
   * @param managedClasses entity, mapped superclass, embeddable, and converter classes
   * @return extracted mappings and any mapping-level notices
   */
  default ExtractionResult extract(Collection<Class<?>> managedClasses) {
    return extract(managedClasses, MappingExtractionOptions.defaults());
  }
}
