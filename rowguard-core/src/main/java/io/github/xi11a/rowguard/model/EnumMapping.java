package io.github.xi11a.rowguard.model;

import java.util.List;
import java.util.Objects;

/**
 * Neutral metadata describing an enum-mapped column.
 *
 * @param style persistence style ({@link EnumStyle#STRING} or {@link EnumStyle#ORDINAL})
 * @param constants enum constant names in declaration order
 * @param nativeDbEnum {@code true} if mapped as a PostgreSQL native enum type via
 *     {@code @JdbcType}/{@code @JdbcTypeCode}
 */
public record EnumMapping(EnumStyle style, List<String> constants, boolean nativeDbEnum) {

  /** Validates and defensively copies {@code constants}. */
  public EnumMapping {
    Objects.requireNonNull(style, "style must not be null");
    constants = constants == null ? List.of() : List.copyOf(constants);
  }
}
