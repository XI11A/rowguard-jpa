package io.github.xi11a.rowguard.model;

/** Coarse Java type category of a mapped column attribute. */
public enum JavaKind {
  /** Java primitive type such as {@code int} or {@code boolean}. */
  PRIMITIVE,
  /** Boxed primitive wrapper such as {@link Integer} or {@link Boolean}. */
  WRAPPER,
  /** {@link String}. */
  STRING,
  /** Java {@code enum} type. */
  ENUM,
  /** Any other mapped Java type (temporal, numeric, association target, etc.). */
  OTHER
}
