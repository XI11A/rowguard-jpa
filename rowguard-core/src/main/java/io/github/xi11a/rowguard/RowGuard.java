package io.github.xi11a.rowguard;

import io.github.xi11a.rowguard.dialect.DbDialect;
import io.github.xi11a.rowguard.engine.IncrementalConfig;
import io.github.xi11a.rowguard.engine.RuleEngine;
import io.github.xi11a.rowguard.mapping.EntityScanner;
import io.github.xi11a.rowguard.mapping.ExtractionResult;
import io.github.xi11a.rowguard.mapping.HibernateMappingExtractor;
import io.github.xi11a.rowguard.mapping.MappingExtractionOptions;
import io.github.xi11a.rowguard.mapping.MappingExtractor;
import io.github.xi11a.rowguard.mapping.NamingStrategyOption;
import io.github.xi11a.rowguard.model.EntityMapping;
import io.github.xi11a.rowguard.model.ScanResult;
import io.github.xi11a.rowguard.rule.Rule;
import io.github.xi11a.rowguard.rule.RuleContext;
import io.github.xi11a.rowguard.rule.Rules;
import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import javax.sql.DataSource;

/** Main library entry point for scanning a database against JPA/Hibernate entity mappings. */
public final class RowGuard {

  private final List<Class<?>> entityClasses;
  private final List<Path> scanPaths;
  private final List<Path> extraClasspath;
  private final DataSource dataSource;
  private final String schema;
  private final NamingStrategyOption namingStrategy;
  private final Map<String, String> hibernateProperties;
  private final List<Rule> rules;
  private final List<String> excludeEntities;
  private final List<String> excludeTables;
  private final List<String> excludeColumns;
  private final int maxFindingsPerRule;
  private final int statementTimeoutSeconds;
  private final boolean assumeDefaultLength;
  private final boolean redactValues;
  private final IncrementalConfig incrementalConfig;
  private final DbDialect dialect;
  private final MappingExtractor mappingExtractor;
  private final RuleEngine ruleEngine;

  private RowGuard(Builder builder) {
    this.entityClasses = List.copyOf(builder.entityClasses);
    this.scanPaths = List.copyOf(builder.scanPaths);
    this.extraClasspath = List.copyOf(builder.extraClasspath);
    this.dataSource = Objects.requireNonNull(builder.dataSource, "dataSource must not be null");
    this.schema = builder.schema == null || builder.schema.isBlank() ? "public" : builder.schema;
    this.namingStrategy =
        builder.namingStrategy == null ? NamingStrategyOption.spring() : builder.namingStrategy;
    this.hibernateProperties = Map.copyOf(builder.hibernateProperties);
    this.rules = resolveRules(builder.rules, builder.includeOptInRules);
    this.excludeEntities = List.copyOf(builder.excludeEntities);
    this.excludeTables = List.copyOf(builder.excludeTables);
    this.excludeColumns = List.copyOf(builder.excludeColumns);
    this.maxFindingsPerRule = builder.maxFindingsPerRule;
    this.statementTimeoutSeconds = builder.statementTimeoutSeconds;
    this.assumeDefaultLength = builder.assumeDefaultLength;
    this.redactValues = builder.redactValues;
    this.incrementalConfig =
        new IncrementalConfig(
            builder.changedSince, builder.watermarkColumn, builder.tableWatermarkColumns);
    if (this.incrementalConfig.enabled()
        && this.incrementalConfig.defaultWatermarkColumn() == null
        && this.incrementalConfig.tableWatermarkColumns().isEmpty()) {
      throw new IllegalStateException(
          "watermarkColumn must be configured when changedSince is set");
    }
    this.dialect = builder.dialect;
    this.mappingExtractor =
        builder.mappingExtractor == null
            ? new HibernateMappingExtractor()
            : builder.mappingExtractor;
    this.ruleEngine = new RuleEngine();

    if (this.entityClasses.isEmpty() && this.scanPaths.isEmpty()) {
      throw new IllegalStateException("Either entityClasses or scanPaths must be provided");
    }
  }

  /** Creates a new {@link Builder} for configuring a {@link RowGuard} scan. */
  public static Builder builder() {
    return new Builder();
  }

  /**
   * Executes the read-only database scan and returns the structured {@link ScanResult}.
   *
   * @return scan result
   * @throws ScanException if scanning entity paths or querying the database fails
   */
  public ScanResult scan() {
    String hibernateDialect = dialect == null ? null : dialect.hibernateDialectClassName();
    MappingExtractionOptions extractionOptions =
        new MappingExtractionOptions(namingStrategy, schema, hibernateProperties, hibernateDialect);

    ExtractionResult extractionResult;
    if (!scanPaths.isEmpty()) {
      EntityScanner scanner = new EntityScanner();
      try (EntityScanner.ScannedClasses scanned = scanner.scanPaths(scanPaths, extraClasspath)) {
        List<Class<?>> combined = new ArrayList<>(entityClasses);
        combined.addAll(scanned.classes());
        extractionResult = mappingExtractor.extract(combined, extractionOptions);
      } catch (IOException e) {
        throw new ScanException("Failed to close scanned entity class loader", e);
      }
    } else {
      extractionResult = mappingExtractor.extract(entityClasses, extractionOptions);
    }

    ExtractionResult filtered = filterExclusions(extractionResult);
    RuleContext context =
        new RuleContext(assumeDefaultLength, maxFindingsPerRule, redactValues, dialect);

    try {
      return ruleEngine.execute(
          filtered,
          dataSource,
          schema,
          rules,
          context,
          statementTimeoutSeconds,
          resolveToolVersion(),
          incrementalConfig,
          dialect);
    } catch (SQLException e) {
      throw new ScanException("Database scan failed: " + e.getMessage(), e);
    }
  }

  private ExtractionResult filterExclusions(ExtractionResult raw) {
    if (excludeEntities.isEmpty() && excludeTables.isEmpty() && excludeColumns.isEmpty()) {
      return raw;
    }
    List<PathMatcher> entityMatchers =
        excludeEntities.stream()
            .map(g -> FileSystems.getDefault().getPathMatcher("glob:" + g))
            .toList();
    List<PathMatcher> tableMatchers =
        excludeTables.stream()
            .map(g -> FileSystems.getDefault().getPathMatcher("glob:" + g))
            .toList();
    List<PathMatcher> columnMatchers =
        excludeColumns.stream()
            .map(g -> FileSystems.getDefault().getPathMatcher("glob:" + g))
            .toList();

    List<EntityMapping> kept =
        raw.entities().stream()
            .filter(
                em -> entityMatchers.stream().noneMatch(m -> m.matches(Path.of(em.entityName()))))
            .filter(em -> tableMatchers.stream().noneMatch(m -> m.matches(Path.of(em.table()))))
            .map(em -> filterEntityColumns(em, columnMatchers))
            .toList();
    return new ExtractionResult(kept, raw.notices());
  }

  private static EntityMapping filterEntityColumns(
      EntityMapping entity, List<PathMatcher> columnMatchers) {
    if (columnMatchers.isEmpty()) {
      return entity;
    }
    List<io.github.xi11a.rowguard.model.ColumnMapping> keptColumns =
        entity.columns().stream()
            .filter(col -> !isColumnExcluded(entity, col, columnMatchers))
            .toList();
    return new EntityMapping(
        entity.entityName(),
        entity.javaClass(),
        entity.schema(),
        entity.table(),
        entity.idColumns(),
        entity.inheritance(),
        keptColumns);
  }

  private static boolean isColumnExcluded(
      EntityMapping entity,
      io.github.xi11a.rowguard.model.ColumnMapping col,
      List<PathMatcher> columnMatchers) {
    Path colName = Path.of(col.column());
    Path entityCol = Path.of(entity.entityName() + "." + col.column());
    Path tableCol = Path.of(entity.table() + "." + col.column());
    Path entityAttr = Path.of(entity.entityName() + "." + col.attributePath());
    return columnMatchers.stream()
        .anyMatch(m ->
            m.matches(colName)
                || m.matches(entityCol)
                || m.matches(tableCol)
                || m.matches(entityAttr));
  }

  private static List<Rule> resolveRules(List<Rule> configured, boolean includeOptInRules) {
    if (configured == null) {
      return includeOptInRules ? Rules.all() : Rules.defaults();
    }
    if (!includeOptInRules) {
      return List.copyOf(configured);
    }
    List<Rule> combined = new ArrayList<>(configured);
    for (Rule rule : Rules.all()) {
      if (rule.optIn()
          && combined.stream().noneMatch(existing -> existing.id().equals(rule.id()))) {
        combined.add(rule);
      }
    }
    return List.copyOf(combined);
  }

  private static String resolveToolVersion() {
    Package pkg = RowGuard.class.getPackage();
    String impl = pkg == null ? null : pkg.getImplementationVersion();
    return impl == null || impl.isBlank() ? "1.0.0-SNAPSHOT" : impl;
  }

  /** Runtime exception thrown when entity loading or database scanning fails. */
  public static final class ScanException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    /** Creates a {@link ScanException} with message and cause. */
    public ScanException(String message, Throwable cause) {
      super(message, cause);
    }
  }

  /** Fluent builder for {@link RowGuard}. */
  public static final class Builder {
    private final List<Class<?>> entityClasses = new ArrayList<>();
    private final List<Path> scanPaths = new ArrayList<>();
    private final List<Path> extraClasspath = new ArrayList<>();
    private final Map<String, String> hibernateProperties = new LinkedHashMap<>();
    private final List<String> excludeEntities = new ArrayList<>();
    private final List<String> excludeTables = new ArrayList<>();
    private final List<String> excludeColumns = new ArrayList<>();
    private DataSource dataSource;
    private String schema = "public";
    private NamingStrategyOption namingStrategy = NamingStrategyOption.spring();
    private List<Rule> rules;
    private boolean includeOptInRules = false;
    private int maxFindingsPerRule = 100;
    private int statementTimeoutSeconds = 30;
    private boolean assumeDefaultLength = false;
    private boolean redactValues = false;
    private Instant changedSince;
    private String watermarkColumn;
    private final Map<String, String> tableWatermarkColumns = new LinkedHashMap<>();
    private DbDialect dialect;
    private MappingExtractor mappingExtractor;

    private Builder() {}

    /** Sets explicit JPA entity classes to scan. */
    public Builder entityClasses(Collection<Class<?>> classes) {
      Objects.requireNonNull(classes, "classes must not be null");
      this.entityClasses.addAll(classes);
      return this;
    }

    /** Adds compiled class directories or JAR files to scan with ClassGraph. */
    public Builder scanPaths(Collection<Path> paths) {
      Objects.requireNonNull(paths, "paths must not be null");
      this.scanPaths.addAll(paths);
      return this;
    }

    /** Adds extra classpath JARs/directories needed to load scanned entities. */
    public Builder extraClasspath(Collection<Path> paths) {
      Objects.requireNonNull(paths, "paths must not be null");
      this.extraClasspath.addAll(paths);
      return this;
    }

    /** Sets the JDBC {@link DataSource} (a read-only database user is strongly recommended). */
    public Builder dataSource(DataSource dataSource) {
      this.dataSource = dataSource;
      return this;
    }

    /** Sets the default PostgreSQL schema (default {@code "public"}). */
    public Builder schema(String schema) {
      this.schema = schema;
      return this;
    }

    /** Sets the physical naming strategy option (default {@code spring}). */
    public Builder namingStrategy(NamingStrategyOption namingStrategy) {
      this.namingStrategy = namingStrategy;
      return this;
    }

    /** Sets an additional Hibernate bootstrap property. */
    public Builder hibernateProperty(String key, String value) {
      Objects.requireNonNull(key, "key must not be null");
      Objects.requireNonNull(value, "value must not be null");
      this.hibernateProperties.put(key, value);
      return this;
    }

    /** Sets the enabled rules (default {@link Rules#defaults()}). */
    public Builder rules(List<Rule> rules) {
      this.rules = rules;
      return this;
    }

    /** Includes opt-in rules such as {@code RG010} alongside default or configured rules. */
    public Builder includeOptInRules(boolean includeOptInRules) {
      this.includeOptInRules = includeOptInRules;
      return this;
    }

    /** Adds a glob pattern excluding matching entity names. */
    public Builder excludeEntity(String glob) {
      Objects.requireNonNull(glob, "glob must not be null");
      this.excludeEntities.add(glob);
      return this;
    }

    /** Adds a glob pattern excluding matching table names. */
    public Builder excludeTable(String glob) {
      Objects.requireNonNull(glob, "glob must not be null");
      this.excludeTables.add(glob);
      return this;
    }

    /**
     * Adds a glob pattern excluding matching columns (matched against {@code column}, {@code
     * Entity.column}, {@code table.column}, and {@code Entity.attributePath}).
     */
    public Builder excludeColumn(String glob) {
      Objects.requireNonNull(glob, "glob must not be null");
      this.excludeColumns.add(glob);
      return this;
    }

    /** Sets the maximum sample rows retrieved per rule per column (default {@code 100}). */
    public Builder maxFindingsPerRule(int maxFindingsPerRule) {
      if (maxFindingsPerRule <= 0) {
        throw new IllegalArgumentException("maxFindingsPerRule must be positive");
      }
      this.maxFindingsPerRule = maxFindingsPerRule;
      return this;
    }

    /** Sets the PostgreSQL statement timeout in seconds (default {@code 30}). */
    public Builder statementTimeoutSeconds(int statementTimeoutSeconds) {
      if (statementTimeoutSeconds <= 0) {
        throw new IllegalArgumentException("statementTimeoutSeconds must be positive");
      }
      this.statementTimeoutSeconds = statementTimeoutSeconds;
      return this;
    }

    /** Enables or disables assuming JPA's 255 default length when no length was written. */
    public Builder assumeDefaultLength(boolean assumeDefaultLength) {
      this.assumeDefaultLength = assumeDefaultLength;
      return this;
    }

    /** Enables or disables redacting observed values in findings. */
    public Builder redactValues(boolean redactValues) {
      this.redactValues = redactValues;
      return this;
    }

    /** Sets an inclusive UTC cutoff instant for incremental scanning against a watermark column. */
    public Builder changedSince(Instant changedSince) {
      this.changedSince = changedSince;
      return this;
    }

    /**
     * Sets the default temporal watermark column name used when {@link #changedSince} is active.
     */
    public Builder watermarkColumn(String watermarkColumn) {
      if (watermarkColumn == null || watermarkColumn.isBlank()) {
        throw new IllegalArgumentException("watermarkColumn must not be blank");
      }
      this.watermarkColumn = watermarkColumn.trim();
      return this;
    }

    /** Sets a per-entity or per-table watermark column override for {@link #changedSince}. */
    public Builder watermarkColumn(String entityOrTable, String column) {
      if (entityOrTable == null || entityOrTable.isBlank()) {
        throw new IllegalArgumentException("entityOrTable must not be blank");
      }
      if (column == null || column.isBlank()) {
        throw new IllegalArgumentException("watermark column must not be blank");
      }
      this.tableWatermarkColumns.put(entityOrTable.trim(), column.trim());
      return this;
    }

    /** Sets the target database dialect explicitly (defaults to JDBC auto-detection). */
    public Builder dialect(DbDialect dialect) {
      this.dialect = dialect;
      return this;
    }

    /** Overrides the {@link MappingExtractor} implementation (useful for testing). */
    public Builder mappingExtractor(MappingExtractor mappingExtractor) {
      this.mappingExtractor = mappingExtractor;
      return this;
    }

    /** Builds a configured {@link RowGuard} instance. */
    public RowGuard build() {
      return new RowGuard(this);
    }
  }
}
