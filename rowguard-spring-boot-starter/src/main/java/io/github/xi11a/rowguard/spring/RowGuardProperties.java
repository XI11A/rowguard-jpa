package io.github.xi11a.rowguard.spring;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for the {@code rowguard-jpa} Spring Boot starter and Actuator endpoint.
 */
@ConfigurationProperties(prefix = "rowguard")
public class RowGuardProperties {

  /** Whether {@code rowguard-jpa} auto-configuration is enabled. */
  private boolean enabled = true;

  /**
   * Default database schema or catalog when entities omit {@code @Table(schema)} (auto-detected
   * from the active {@code DbDialect} when unset).
   */
  private String schema;

  /** Physical naming strategy ({@code spring}, {@code jpa}, or custom FQCN). */
  private String namingStrategy = "spring";

  /** Explicit rule IDs, or empty for default rules. */
  private List<String> rules = new ArrayList<>();

  /** Whether opt-in rules such as {@code RG010} are included. */
  private boolean includeOptIn = false;

  /** Glob patterns excluding matching entity names. */
  private List<String> excludeEntities = new ArrayList<>();

  /** Glob patterns excluding matching table names. */
  private List<String> excludeTables = new ArrayList<>();

  /** Glob patterns excluding matching column names/paths. */
  private List<String> excludeColumns = new ArrayList<>();

  /** Whether String fields without explicit {@code @Column(length)} are checked against 255. */
  private boolean assumeDefaultLength = false;

  /**
   * Whether observed database values are masked in Actuator responses (safe default {@code true}).
   */
  private boolean redactValues = true;

  /** Maximum sampled bad rows per rule per column. */
  private int maxFindingsPerRule = 100;

  /** PostgreSQL statement timeout in seconds. */
  private int statementTimeoutSeconds = 30;

  /** How long scan results are cached across Actuator reads ({@code PT0S} disables caching). */
  private Duration cacheTtl = Duration.ofMinutes(5);

  /** Optional ISO-8601 UTC cutoff instant for incremental scanning. */
  private String changedSince;

  /** Default watermark column when {@link #changedSince} is configured. */
  private String watermarkColumn;

  /** Per-entity or per-table watermark column overrides. */
  private Map<String, String> tableWatermarkColumns = new LinkedHashMap<>();

  /** Additional Hibernate bootstrap properties. */
  private Map<String, String> hibernateProperties = new LinkedHashMap<>();

  /** Returns whether auto-configuration is enabled. */
  public boolean isEnabled() {
    return enabled;
  }

  /** Sets whether auto-configuration is enabled. */
  public void setEnabled(boolean enabled) {
    this.enabled = enabled;
  }

  /** Returns the target default schema. */
  public String getSchema() {
    return schema;
  }

  /** Sets the target default schema. */
  public void setSchema(String schema) {
    this.schema = schema;
  }

  /** Returns the configured physical naming strategy. */
  public String getNamingStrategy() {
    return namingStrategy;
  }

  /** Sets the physical naming strategy. */
  public void setNamingStrategy(String namingStrategy) {
    this.namingStrategy = namingStrategy;
  }

  /** Returns explicit rule IDs, or empty for defaults. */
  public List<String> getRules() {
    return rules;
  }

  /** Sets explicit rule IDs. */
  public void setRules(List<String> rules) {
    this.rules = rules == null ? new ArrayList<>() : new ArrayList<>(rules);
  }

  /** Returns whether opt-in rules are included. */
  public boolean isIncludeOptIn() {
    return includeOptIn;
  }

  /** Sets whether opt-in rules are included. */
  public void setIncludeOptIn(boolean includeOptIn) {
    this.includeOptIn = includeOptIn;
  }

  /** Returns entity exclusion globs. */
  public List<String> getExcludeEntities() {
    return excludeEntities;
  }

  /** Sets entity exclusion globs. */
  public void setExcludeEntities(List<String> excludeEntities) {
    this.excludeEntities =
        excludeEntities == null ? new ArrayList<>() : new ArrayList<>(excludeEntities);
  }

  /** Returns table exclusion globs. */
  public List<String> getExcludeTables() {
    return excludeTables;
  }

  /** Sets table exclusion globs. */
  public void setExcludeTables(List<String> excludeTables) {
    this.excludeTables = excludeTables == null ? new ArrayList<>() : new ArrayList<>(excludeTables);
  }

  /** Returns column exclusion globs. */
  public List<String> getExcludeColumns() {
    return excludeColumns;
  }

  /** Sets column exclusion globs. */
  public void setExcludeColumns(List<String> excludeColumns) {
    this.excludeColumns =
        excludeColumns == null ? new ArrayList<>() : new ArrayList<>(excludeColumns);
  }

  /** Returns whether default String length 255 is assumed. */
  public boolean isAssumeDefaultLength() {
    return assumeDefaultLength;
  }

  /** Sets whether default String length 255 is assumed. */
  public void setAssumeDefaultLength(boolean assumeDefaultLength) {
    this.assumeDefaultLength = assumeDefaultLength;
  }

  /** Returns whether observed values are redacted. */
  public boolean isRedactValues() {
    return redactValues;
  }

  /** Sets whether observed values are redacted. */
  public void setRedactValues(boolean redactValues) {
    this.redactValues = redactValues;
  }

  /** Returns max findings sampled per rule per column. */
  public int getMaxFindingsPerRule() {
    return maxFindingsPerRule;
  }

  /** Sets max findings sampled per rule per column. */
  public void setMaxFindingsPerRule(int maxFindingsPerRule) {
    this.maxFindingsPerRule = maxFindingsPerRule;
  }

  /** Returns PostgreSQL statement timeout in seconds. */
  public int getStatementTimeoutSeconds() {
    return statementTimeoutSeconds;
  }

  /** Sets PostgreSQL statement timeout in seconds. */
  public void setStatementTimeoutSeconds(int statementTimeoutSeconds) {
    this.statementTimeoutSeconds = statementTimeoutSeconds;
  }

  /** Returns cache TTL for Actuator scan reads. */
  public Duration getCacheTtl() {
    return cacheTtl;
  }

  /** Sets cache TTL for Actuator scan reads. */
  public void setCacheTtl(Duration cacheTtl) {
    this.cacheTtl = cacheTtl == null ? Duration.ZERO : cacheTtl;
  }

  /** Returns optional ISO-8601 UTC cutoff instant. */
  public String getChangedSince() {
    return changedSince;
  }

  /** Sets optional ISO-8601 UTC cutoff instant. */
  public void setChangedSince(String changedSince) {
    this.changedSince = changedSince;
  }

  /** Returns default watermark column name. */
  public String getWatermarkColumn() {
    return watermarkColumn;
  }

  /** Sets default watermark column name. */
  public void setWatermarkColumn(String watermarkColumn) {
    this.watermarkColumn = watermarkColumn;
  }

  /** Returns per-table watermark column overrides. */
  public Map<String, String> getTableWatermarkColumns() {
    return tableWatermarkColumns;
  }

  /** Sets per-table watermark column overrides. */
  public void setTableWatermarkColumns(Map<String, String> tableWatermarkColumns) {
    this.tableWatermarkColumns =
        tableWatermarkColumns == null
            ? new LinkedHashMap<>()
            : new LinkedHashMap<>(tableWatermarkColumns);
  }

  /** Returns extra Hibernate properties. */
  public Map<String, String> getHibernateProperties() {
    return hibernateProperties;
  }

  /** Sets extra Hibernate properties. */
  public void setHibernateProperties(Map<String, String> hibernateProperties) {
    this.hibernateProperties =
        hibernateProperties == null
            ? new LinkedHashMap<>()
            : new LinkedHashMap<>(hibernateProperties);
  }
}
