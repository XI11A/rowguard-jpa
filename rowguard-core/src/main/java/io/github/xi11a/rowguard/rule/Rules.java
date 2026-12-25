package io.github.xi11a.rowguard.rule;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/** Registry of built-in rowguard-jpa rules. */
public final class Rules {

  private static final List<Rule> ALL =
      List.of(
          new UnknownEnumStringRule(),
          new EnumOrdinalOutOfRangeRule(),
          new NullInPrimitiveRule(),
          new NullInNonNullableRule(),
          new StringExceedsLengthRule(),
          new NumericOverflowRule(),
          new InvalidUuidRule(),
          new InvalidTemporalFormatRule(),
          new InvalidJsonShapeRule(),
          new OrphanForeignKeyRule());

  private static final List<Rule> DEFAULTS = ALL.stream().filter(rule -> !rule.optIn()).toList();

  private static final Map<String, Rule> BY_ID;

  static {
    Map<String, Rule> map = new LinkedHashMap<>();
    for (Rule rule : ALL) {
      map.put(rule.id(), rule);
    }
    BY_ID = Map.copyOf(map);
  }

  private Rules() {}

  /** Returns all built-in rules in canonical order ({@code RG001}–{@code RG010}). */
  public static List<Rule> all() {
    return ALL;
  }

  /**
   * Returns all default-enabled rules in canonical order ({@code RG001}–{@code RG009}, excluding
   * opt-in rules such as {@code RG010}).
   */
  public static List<Rule> defaults() {
    return DEFAULTS;
  }

  /**
   * Resolves a list of rule IDs (e.g. {@code "RG001,RG003"}).
   *
   * @param ids comma-separated or discrete rule IDs
   * @return resolved rules in the requested order
   * @throws IllegalArgumentException if any rule ID is unknown
   */
  public static List<Rule> byIds(List<String> ids) {
    Objects.requireNonNull(ids, "ids must not be null");
    return ids.stream()
        .map(id -> {
          String normalized = id.trim().toUpperCase(Locale.ROOT);
          Rule rule = BY_ID.get(normalized);
          if (rule == null) {
            throw new IllegalArgumentException("Unknown rule ID: " + id);
          }
          return rule;
        })
        .toList();
  }
}
