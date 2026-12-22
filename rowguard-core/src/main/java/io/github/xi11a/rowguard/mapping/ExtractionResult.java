package io.github.xi11a.rowguard.mapping;

import io.github.xi11a.rowguard.model.EntityMapping;
import java.util.List;

/**
 * Output of {@link MappingExtractor#extract}.
 *
 * @param entities extracted neutral entity mappings
 * @param notices diagnostic or skip notices raised while inspecting mappings
 */
public record ExtractionResult(List<EntityMapping> entities, List<ExtractionNotice> notices) {

  /** Defensively copies entity and notice lists. */
  public ExtractionResult {
    entities = entities == null ? List.of() : List.copyOf(entities);
    notices = notices == null ? List.of() : List.copyOf(notices);
  }
}
