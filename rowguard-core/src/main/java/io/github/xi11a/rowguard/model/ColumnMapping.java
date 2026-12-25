package io.github.xi11a.rowguard.model;

import java.util.Objects;

/**
 * Neutral metadata describing a single mapped column on an entity table.
 *
 * @param attributePath logical attribute path (for example {@code "address.zip"} for embeddables)
 * @param column physical column name in the database
 * @param javaKind coarse Java type category
 * @param javaType fully qualified Java type name
 * @param javaPrimitive {@code true} if the Java field/property type is a primitive
 * @param declaredNullable {@code true} if the JPA/Hibernate mapping allows null values
 * @param declaredLength declared character length for string columns, set only when {@code
 *     lengthExplicit} is {@code true}
 * @param lengthExplicit {@code true} only when {@code @Column(length = ...)} was written explicitly
 * @param enumMapping enum details when {@code javaKind == JavaKind.ENUM}, otherwise {@code null}
 * @param hasConverter {@code true} when a custom JPA {@code AttributeConverter} applies
 * @param partOfSubclassInSingleTable {@code true} if declared on a subclass in a {@code
 *     SINGLE_TABLE} hierarchy
 * @param jsonShape expected JSON shape when mapped as JSON, otherwise {@link JsonShape#NONE}
 * @param foreignKeyTarget referenced parent target for single-column
 *     {@code @ManyToOne}/{@code @OneToOne} associations, otherwise {@code null}
 */
public record ColumnMapping(
    String attributePath,
    String column,
    JavaKind javaKind,
    String javaType,
    boolean javaPrimitive,
    boolean declaredNullable,
    Integer declaredLength,
    boolean lengthExplicit,
    EnumMapping enumMapping,
    boolean hasConverter,
    boolean partOfSubclassInSingleTable,
    JsonShape jsonShape,
    ForeignKeyTarget foreignKeyTarget) {

  /** Validates required fields and length/JSON invariants of a column mapping. */
  public ColumnMapping {
    Objects.requireNonNull(attributePath, "attributePath must not be null");
    Objects.requireNonNull(column, "column must not be null");
    Objects.requireNonNull(javaKind, "javaKind must not be null");
    Objects.requireNonNull(javaType, "javaType must not be null");
    if (!lengthExplicit) {
      declaredLength = null;
    }
    jsonShape = jsonShape == null ? JsonShape.NONE : jsonShape;
  }

  /**
   * Backward-compatible constructor defaulting {@code jsonShape} to {@link JsonShape#NONE} and
   * {@code foreignKeyTarget} to {@code null}.
   */
  public ColumnMapping(
      String attributePath,
      String column,
      JavaKind javaKind,
      String javaType,
      boolean javaPrimitive,
      boolean declaredNullable,
      Integer declaredLength,
      boolean lengthExplicit,
      EnumMapping enumMapping,
      boolean hasConverter,
      boolean partOfSubclassInSingleTable) {
    this(
        attributePath,
        column,
        javaKind,
        javaType,
        javaPrimitive,
        declaredNullable,
        declaredLength,
        lengthExplicit,
        enumMapping,
        hasConverter,
        partOfSubclassInSingleTable,
        JsonShape.NONE,
        null);
  }

  /** Backward-compatible constructor defaulting {@code foreignKeyTarget} to {@code null}. */
  public ColumnMapping(
      String attributePath,
      String column,
      JavaKind javaKind,
      String javaType,
      boolean javaPrimitive,
      boolean declaredNullable,
      Integer declaredLength,
      boolean lengthExplicit,
      EnumMapping enumMapping,
      boolean hasConverter,
      boolean partOfSubclassInSingleTable,
      JsonShape jsonShape) {
    this(
        attributePath,
        column,
        javaKind,
        javaType,
        javaPrimitive,
        declaredNullable,
        declaredLength,
        lengthExplicit,
        enumMapping,
        hasConverter,
        partOfSubclassInSingleTable,
        jsonShape,
        null);
  }
}
