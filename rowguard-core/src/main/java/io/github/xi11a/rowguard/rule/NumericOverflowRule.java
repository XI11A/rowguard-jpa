package io.github.xi11a.rowguard.rule;

import io.github.xi11a.rowguard.model.ColumnMapping;
import io.github.xi11a.rowguard.model.EntityMapping;
import io.github.xi11a.rowguard.model.Severity;
import io.github.xi11a.rowguard.sql.SchemaIntrospector.ColumnMetadata;
import io.github.xi11a.rowguard.sql.SqlIdentifier;
import java.math.BigDecimal;
import java.util.Map;

/**
 * {@code RG006}: Detects numeric column values outside the representable range of the mapped Java
 * numeric field type ({@code byte}, {@code short}, {@code int}, {@code long}, {@code float}, or
 * their wrapper counterparts).
 */
public final class NumericOverflowRule implements Rule {

  private record NumericBounds(BigDecimal min, BigDecimal max) {}

  private static final BigDecimal FLOAT_MAX = BigDecimal.valueOf(Float.MAX_VALUE);

  private static final Map<String, NumericBounds> BOUNDS_BY_JAVA_TYPE =
      Map.ofEntries(
          Map.entry(
              "byte",
              new NumericBounds(
                  BigDecimal.valueOf(Byte.MIN_VALUE), BigDecimal.valueOf(Byte.MAX_VALUE))),
          Map.entry(
              Byte.class.getName(),
              new NumericBounds(
                  BigDecimal.valueOf(Byte.MIN_VALUE), BigDecimal.valueOf(Byte.MAX_VALUE))),
          Map.entry(
              "short",
              new NumericBounds(
                  BigDecimal.valueOf(Short.MIN_VALUE), BigDecimal.valueOf(Short.MAX_VALUE))),
          Map.entry(
              Short.class.getName(),
              new NumericBounds(
                  BigDecimal.valueOf(Short.MIN_VALUE), BigDecimal.valueOf(Short.MAX_VALUE))),
          Map.entry(
              "int",
              new NumericBounds(
                  BigDecimal.valueOf(Integer.MIN_VALUE), BigDecimal.valueOf(Integer.MAX_VALUE))),
          Map.entry(
              Integer.class.getName(),
              new NumericBounds(
                  BigDecimal.valueOf(Integer.MIN_VALUE), BigDecimal.valueOf(Integer.MAX_VALUE))),
          Map.entry(
              "long",
              new NumericBounds(
                  BigDecimal.valueOf(Long.MIN_VALUE), BigDecimal.valueOf(Long.MAX_VALUE))),
          Map.entry(
              Long.class.getName(),
              new NumericBounds(
                  BigDecimal.valueOf(Long.MIN_VALUE), BigDecimal.valueOf(Long.MAX_VALUE))),
          Map.entry("float", new NumericBounds(FLOAT_MAX.negate(), FLOAT_MAX)),
          Map.entry(Float.class.getName(), new NumericBounds(FLOAT_MAX.negate(), FLOAT_MAX)));

  @Override
  public String id() {
    return "RG006";
  }

  @Override
  public String title() {
    return "NUMERIC_OVERFLOW";
  }

  @Override
  public Severity severity() {
    return Severity.ERROR;
  }

  @Override
  public String description() {
    return "Numeric column contains a value outside the range of the mapped Java numeric type.";
  }

  @Override
  public boolean appliesTo(ColumnMapping column, RuleContext context) {
    return !column.hasConverter() && BOUNDS_BY_JAVA_TYPE.containsKey(column.javaType());
  }

  @Override
  public String checkTypeCompatibility(ColumnMapping column, ColumnMetadata dbColumn) {
    return checkTypeCompatibility(column, dbColumn, RuleContext.defaults());
  }

  @Override
  public String checkTypeCompatibility(
      ColumnMapping column, ColumnMetadata dbColumn, RuleContext context) {
    if (!context.dialect().isNumericType(dbColumn)) {
      return "Column "
          + dbColumn.name()
          + " has non-numeric database type '"
          + dbColumn.dataType()
          + "' but is mapped as Java '"
          + column.javaType()
          + "'; skipping RG006.";
    }
    return null;
  }

  @Override
  public Probe buildProbe(
      EntityMapping entity,
      ColumnMapping column,
      String schema,
      String table,
      String dbColumnName,
      RuleContext context) {
    NumericBounds bounds = BOUNDS_BY_JAVA_TYPE.get(column.javaType());
    if (bounds == null) {
      throw new IllegalStateException(
          "RG006 cannot build probe for unsupported Java type: " + column.javaType());
    }
    var dialect = context.dialect();
    String quotedCol = dialect.quoteIdentifier(dbColumnName);
    var fragment = dialect.numericOverflowPredicate(quotedCol, bounds.min(), bounds.max());
    return Probe.of(
        dialect,
        schema,
        table,
        entity.idColumns(),
        dialect.castAsTextExpr(quotedCol),
        fragment.sql(),
        fragment.params());
  }

  @Override
  public String formatMessage(EntityMapping entity, ColumnMapping column, String observedValue) {
    NumericBounds bounds = BOUNDS_BY_JAVA_TYPE.get(column.javaType());
    String range =
        bounds == null
            ? column.javaType()
            : "[" + bounds.min().toPlainString() + ", " + bounds.max().toPlainString() + "]";
    return "Column '"
        + column.column()
        + "' on "
        + entity.entityName()
        + " contains value "
        + observedValue
        + " outside Java type '"
        + column.javaType()
        + "' range "
        + range
        + ".";
  }

  @Override
  public String suggestedSql(
      String schema,
      String table,
      String dbColumnName,
      ColumnMapping column,
      String observedValue) {
    String quotedCol = SqlIdentifier.quote(dbColumnName);
    return "SELECT * FROM "
        + SqlIdentifier.qualifiedTable(schema, table)
        + " WHERE "
        + quotedCol
        + " < <min_bound> OR "
        + quotedCol
        + " > <max_bound>; -- widen Java field type or fix out-of-range rows";
  }

  @Override
  public String hint(EntityMapping entity, ColumnMapping column) {
    return "Widen field '"
        + column.attributePath()
        + "' (for example int -> long/BigDecimal) or clamp out-of-range database values.";
  }
}
