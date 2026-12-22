package io.github.xi11a.rowguard.model;

/** Storage representation for a JPA {@code @Enumerated} column. */
public enum EnumStyle {
  /** Stored by enum constant name ({@code EnumType.STRING}). */
  STRING,
  /** Stored by zero-based declaration ordinal ({@code EnumType.ORDINAL}). */
  ORDINAL
}
