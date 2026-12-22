package io.github.xi11a.rowguard.model;

/** Inheritance strategy of a mapped JPA entity hierarchy. */
public enum InheritanceKind {
  /** Entity is not part of an inheritance hierarchy. */
  NONE,
  /** {@code @Inheritance(strategy = InheritanceType.SINGLE_TABLE)}. */
  SINGLE_TABLE,
  /** {@code @Inheritance(strategy = InheritanceType.JOINED)}. */
  JOINED,
  /** {@code @Inheritance(strategy = InheritanceType.TABLE_PER_CLASS)}. */
  TABLE_PER_CLASS
}
