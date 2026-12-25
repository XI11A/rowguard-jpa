package io.github.xi11a.rowguard.model;

/** Expected top-level JSON structure for a JSON-mapped JPA column. */
public enum JsonShape {
  /** Column is not mapped as JSON. */
  NONE,
  /** Column accepts any valid JSON value (for example {@code String} or {@code JsonNode}). */
  ANY,
  /** Column expects a JSON object ({@code Map} or POJO/record). */
  OBJECT,
  /** Column expects a JSON array ({@code List}/{@code Set}/{@code Collection}/array). */
  ARRAY
}
