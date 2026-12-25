package io.github.xi11a.rowguard.engine;

import io.github.xi11a.rowguard.dialect.DbDialect;
import io.github.xi11a.rowguard.dialect.DialectRegistry;
import io.github.xi11a.rowguard.mapping.ExtractionNotice;
import io.github.xi11a.rowguard.mapping.ExtractionResult;
import io.github.xi11a.rowguard.model.ColumnMapping;
import io.github.xi11a.rowguard.model.ColumnSummary;
import io.github.xi11a.rowguard.model.EntityMapping;
import io.github.xi11a.rowguard.model.Finding;
import io.github.xi11a.rowguard.model.ForeignKeyTarget;
import io.github.xi11a.rowguard.model.Meta;
import io.github.xi11a.rowguard.model.Notice;
import io.github.xi11a.rowguard.model.ScanResult;
import io.github.xi11a.rowguard.rule.OrphanForeignKeyRule;
import io.github.xi11a.rowguard.rule.Probe;
import io.github.xi11a.rowguard.rule.Rule;
import io.github.xi11a.rowguard.rule.RuleContext;
import io.github.xi11a.rowguard.rule.SqlParam;
import io.github.xi11a.rowguard.sql.SchemaIntrospector;
import io.github.xi11a.rowguard.sql.SchemaIntrospector.ColumnMetadata;
import io.github.xi11a.rowguard.sql.SchemaIntrospector.TableMetadata;
import io.github.xi11a.rowguard.sql.SqlGuard;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import javax.sql.DataSource;

/**
 * Executes pushdown SQL {@link Probe}s for extracted {@link EntityMapping}s inside a read-only
 * database transaction.
 */
public final class RuleEngine {

  private static final int MAX_OBSERVED_VALUE_LENGTH = 80;
  private static final String REDACTED_MARKER = "\u00abredacted\u00bb";

  private final SchemaIntrospector customIntrospector;

  /** Creates a rule engine resolving {@link SchemaIntrospector} per active {@link DbDialect}. */
  public RuleEngine() {
    this.customIntrospector = null;
  }

  /**
   * Creates a rule engine with a custom {@link SchemaIntrospector}.
   *
   * @param introspector schema metadata reader
   */
  public RuleEngine(SchemaIntrospector introspector) {
    this.customIntrospector = Objects.requireNonNull(introspector, "introspector must not be null");
  }

  /**
   * Scans the database for all violations of {@code rules} across {@code extractionResult}.
   *
   * @param extractionResult extracted entity mappings and mapping-level notices
   * @param dataSource target database data source
   * @param defaultSchema fallback schema when an entity does not specify one
   * @param rules enabled rules
   * @param ruleContext scan rule options
   * @param statementTimeoutSeconds statement timeout in seconds
   * @param toolVersion version recorded in {@link Meta}
   * @return scan result
   * @throws SQLException on JDBC failure
   */
  public ScanResult execute(
      ExtractionResult extractionResult,
      DataSource dataSource,
      String defaultSchema,
      List<Rule> rules,
      RuleContext ruleContext,
      int statementTimeoutSeconds,
      String toolVersion)
      throws SQLException {
    return execute(
        extractionResult,
        dataSource,
        defaultSchema,
        rules,
        ruleContext,
        statementTimeoutSeconds,
        toolVersion,
        IncrementalConfig.none());
  }

  /**
   * Scans the database for all violations of {@code rules} across {@code extractionResult},
   * optionally narrowing probes to rows at or after {@code incrementalConfig.changedSince()}.
   *
   * @param extractionResult extracted entity mappings and mapping-level notices
   * @param dataSource target database data source
   * @param defaultSchema fallback schema when an entity does not specify one
   * @param rules enabled rules
   * @param ruleContext scan rule options
   * @param statementTimeoutSeconds statement timeout in seconds
   * @param toolVersion version recorded in {@link Meta}
   * @param incrementalConfig incremental timestamp watermark settings
   * @return scan result
   * @throws SQLException on JDBC failure
   */
  public ScanResult execute(
      ExtractionResult extractionResult,
      DataSource dataSource,
      String defaultSchema,
      List<Rule> rules,
      RuleContext ruleContext,
      int statementTimeoutSeconds,
      String toolVersion,
      IncrementalConfig incrementalConfig)
      throws SQLException {
    return execute(
        extractionResult,
        dataSource,
        defaultSchema,
        rules,
        ruleContext,
        statementTimeoutSeconds,
        toolVersion,
        incrementalConfig,
        null);
  }

  /**
   * Scans the database using {@code dialectOverride} (or auto-detecting from JDBC connection
   * metadata when {@code dialectOverride} is {@code null}).
   *
   * @param extractionResult extracted entity mappings and mapping-level notices
   * @param dataSource target database data source
   * @param defaultSchema fallback schema when an entity does not specify one (may be {@code null})
   * @param rules enabled rules
   * @param ruleContext scan rule options
   * @param statementTimeoutSeconds statement timeout in seconds
   * @param toolVersion version recorded in {@link Meta}
   * @param incrementalConfig incremental timestamp watermark settings
   * @param dialectOverride explicit database dialect, or {@code null} to auto-detect
   * @return scan result
   * @throws SQLException on JDBC failure
   */
  public ScanResult execute(
      ExtractionResult extractionResult,
      DataSource dataSource,
      String defaultSchema,
      List<Rule> rules,
      RuleContext ruleContext,
      int statementTimeoutSeconds,
      String toolVersion,
      IncrementalConfig incrementalConfig,
      DbDialect dialectOverride)
      throws SQLException {
    Objects.requireNonNull(extractionResult, "extractionResult must not be null");
    Objects.requireNonNull(dataSource, "dataSource must not be null");
    Objects.requireNonNull(rules, "rules must not be null");
    Objects.requireNonNull(ruleContext, "ruleContext must not be null");
    Objects.requireNonNull(incrementalConfig, "incrementalConfig must not be null");

    Instant startedAt = Instant.now();
    List<Notice> notices = new ArrayList<>();
    for (ExtractionNotice en : extractionResult.notices()) {
      notices.add(new Notice(en.level(), en.entity(), en.code(), en.message()));
    }

    List<ColumnSummary> summaries = new ArrayList<>();
    List<Finding> findings = new ArrayList<>();

    DbExecutionOutcome outcome =
        ReadOnlyConnectionSupport.inReadOnlyTransaction(
            dataSource,
            dialectOverride,
            statementTimeoutSeconds,
            conn -> {
              DbDialect activeDialect =
                  dialectOverride != null ? dialectOverride : DialectRegistry.forConnection(conn);
              RuleContext activeContext =
                  new RuleContext(
                      ruleContext.assumeDefaultLength(),
                      ruleContext.maxFindingsPerRule(),
                      ruleContext.redactValues(),
                      activeDialect);
              SchemaIntrospector activeIntrospector =
                  customIntrospector != null
                      ? customIntrospector
                      : new SchemaIntrospector(activeDialect);
              String effectiveDefaultSchema = activeDialect.defaultSchema(conn, defaultSchema);

              DatabaseMetaData dbMeta = conn.getMetaData();
              String dbProduct =
                  nonNull(
                      dbMeta == null ? null : dbMeta.getDatabaseProductName(),
                      activeDialect.displayName());
              String dbVersion =
                  nonNull(dbMeta == null ? null : dbMeta.getDatabaseProductVersion(), "unknown");
              int entitiesScanned = 0;
              int columnsScanned = 0;
              Map<String, TableMetadata> tableCache = new LinkedHashMap<>();

              for (EntityMapping entity : extractionResult.entities()) {
                String schema =
                    entity.schema() != null && !entity.schema().isBlank()
                        ? entity.schema()
                        : effectiveDefaultSchema;
                TableMetadata tableMeta =
                    inspectTableCached(
                        conn, activeIntrospector, schema, entity.table(), tableCache);
                if (!tableMeta.exists()) {
                  notices.add(
                      new Notice(
                          "SKIPPED",
                          entity.entityName(),
                          "MISSING_TABLE",
                          "Table "
                              + schema
                              + "."
                              + entity.table()
                              + " was not found in information_schema.columns; skipping entity."));
                  continue;
                }

                List<String> verifiedIdCols = resolveIdColumns(entity, tableMeta, schema, notices);
                if (verifiedIdCols == null) {
                  continue;
                }

                String verifiedWatermarkCol = null;
                if (incrementalConfig.enabled()) {
                  String requestedWatermark =
                      incrementalConfig.resolveWatermarkColumn(entity, schema);
                  if (requestedWatermark == null) {
                    notices.add(
                        new Notice(
                            "SKIPPED",
                            entity.entityName(),
                            "MISSING_WATERMARK_COLUMN",
                            "No watermark column configured for "
                                + entity.entityName()
                                + " under --changed-since; skipping entity."));
                    continue;
                  }
                  ColumnMetadata wmMeta = tableMeta.findColumn(requestedWatermark);
                  if (wmMeta == null) {
                    notices.add(
                        new Notice(
                            "SKIPPED",
                            entity.entityName(),
                            "MISSING_WATERMARK_COLUMN",
                            "Watermark column '"
                                + requestedWatermark
                                + "' on "
                                + schema
                                + "."
                                + entity.table()
                                + " was not found in information_schema.columns; skipping entity."));
                    continue;
                  }
                  if (!activeDialect.isTemporalWatermarkType(wmMeta)) {
                    notices.add(
                        new Notice(
                            "SKIPPED",
                            entity.entityName(),
                            "INVALID_WATERMARK_COLUMN",
                            "Watermark column '"
                                + wmMeta.name()
                                + "' on "
                                + schema
                                + "."
                                + entity.table()
                                + " has non-temporal type '"
                                + wmMeta.dataType()
                                + "'; skipping entity."));
                    continue;
                  }
                  verifiedWatermarkCol = wmMeta.name();
                }

                entitiesScanned++;
                EntityMapping verifiedEntity =
                    new EntityMapping(
                        entity.entityName(),
                        entity.javaClass(),
                        schema,
                        entity.table(),
                        verifiedIdCols,
                        entity.inheritance(),
                        entity.columns());

                for (ColumnMapping col : entity.columns()) {
                  ColumnMetadata dbCol = tableMeta.findColumn(col.column());
                  if (dbCol == null) {
                    notices.add(
                        new Notice(
                            "SKIPPED",
                            entity.entityName(),
                            "MISSING_COLUMN",
                            "Column '"
                                + col.column()
                                + "' on "
                                + schema
                                + "."
                                + entity.table()
                                + " was not found in information_schema.columns; skipping column."));
                    continue;
                  }

                  if (col.hasConverter()) {
                    notices.add(
                        new Notice(
                            "SKIPPED",
                            entity.entityName(),
                            "CUSTOM_CONVERTER",
                            "Column '"
                                + dbCol.name()
                                + "' on "
                                + schema
                                + "."
                                + entity.table()
                                + " uses a custom AttributeConverter; skipping value-semantic rules."));
                    continue;
                  }

                  columnsScanned++;
                  for (Rule rule : rules) {
                    if (!rule.appliesTo(col, activeContext)) {
                      continue;
                    }
                    Probe probe;
                    if (rule instanceof OrphanForeignKeyRule orphanRule) {
                      ForeignKeyTarget fkTarget = col.foreignKeyTarget();
                      if (fkTarget == null) {
                        continue;
                      }
                      String targetSchema =
                          fkTarget.targetSchema() != null && !fkTarget.targetSchema().isBlank()
                              ? fkTarget.targetSchema()
                              : effectiveDefaultSchema;
                      TableMetadata targetTableMeta =
                          inspectTableCached(
                              conn,
                              activeIntrospector,
                              targetSchema,
                              fkTarget.targetTable(),
                              tableCache);
                      if (!targetTableMeta.exists()) {
                        notices.add(
                            new Notice(
                                "SKIPPED",
                                entity.entityName(),
                                "MISSING_TARGET_TABLE",
                                "Target table "
                                    + targetSchema
                                    + "."
                                    + fkTarget.targetTable()
                                    + " referenced by '"
                                    + dbCol.name()
                                    + "' was not found in information_schema.columns; skipping RG010."));
                        continue;
                      }
                      ColumnMetadata targetDbCol =
                          targetTableMeta.findColumn(fkTarget.targetColumn());
                      if (targetDbCol == null) {
                        notices.add(
                            new Notice(
                                "SKIPPED",
                                entity.entityName(),
                                "MISSING_TARGET_COLUMN",
                                "Target column '"
                                    + fkTarget.targetColumn()
                                    + "' on "
                                    + targetSchema
                                    + "."
                                    + fkTarget.targetTable()
                                    + " referenced by '"
                                    + dbCol.name()
                                    + "' was not found in information_schema.columns; skipping RG010."));
                        continue;
                      }
                      String fkIncompatibility =
                          orphanRule.checkTargetCompatibility(
                              col, dbCol, targetDbCol, activeContext);
                      if (fkIncompatibility != null) {
                        notices.add(
                            new Notice(
                                "SKIPPED",
                                entity.entityName(),
                                "TYPE_MISMATCH",
                                fkIncompatibility));
                        continue;
                      }
                      probe =
                          orphanRule.buildProbe(
                              verifiedEntity,
                              col,
                              schema,
                              entity.table(),
                              dbCol.name(),
                              targetSchema,
                              fkTarget.targetTable(),
                              targetDbCol.name(),
                              activeContext);
                    } else {
                      String incompatibility =
                          rule.checkTypeCompatibility(col, dbCol, activeContext);
                      if (incompatibility != null) {
                        notices.add(
                            new Notice(
                                "SKIPPED", entity.entityName(), "TYPE_MISMATCH", incompatibility));
                        continue;
                      }
                      probe =
                          rule.buildProbe(
                              verifiedEntity,
                              col,
                              schema,
                              entity.table(),
                              dbCol.name(),
                              activeContext);
                    }
                    if (incrementalConfig.enabled()) {
                      probe =
                          probe.withWatermark(
                              activeDialect,
                              schema,
                              entity.table(),
                              verifiedWatermarkCol,
                              incrementalConfig.changedSince());
                    }
                    long totalBad = executeCount(conn, probe, statementTimeoutSeconds);
                    if (totalBad > 0) {
                      List<Finding> sampled =
                          executeSamples(
                              conn,
                              probe,
                              rule,
                              verifiedEntity,
                              col,
                              schema,
                              entity.table(),
                              dbCol.name(),
                              activeContext,
                              statementTimeoutSeconds);
                      findings.addAll(sampled);
                      summaries.add(
                          new ColumnSummary(
                              entity.entityName(),
                              entity.table(),
                              dbCol.name(),
                              rule.id(),
                              totalBad,
                              sampled.size()));
                    }
                  }
                }
              }
              return new DbExecutionOutcome(
                  dbProduct, dbVersion, effectiveDefaultSchema, entitiesScanned, columnsScanned);
            });

    Instant finishedAt = Instant.now();
    long durationMs = Math.max(0L, Duration.between(startedAt, finishedAt).toMillis());
    Meta meta =
        new Meta(
            nonNull(toolVersion, "1.0.0-SNAPSHOT"),
            startedAt,
            finishedAt,
            durationMs,
            outcome.dbProduct(),
            outcome.dbVersion(),
            outcome.resolvedSchema(),
            outcome.entitiesScanned(),
            outcome.columnsScanned(),
            rules.stream().map(Rule::id).toList(),
            ruleContext.redactValues());

    return new ScanResult(meta, summaries, findings, notices);
  }

  private static List<String> resolveIdColumns(
      EntityMapping entity, TableMetadata tableMeta, String schema, List<Notice> notices) {
    if (entity.idColumns().isEmpty()) {
      notices.add(
          new Notice(
              "SKIPPED",
              entity.entityName(),
              "MISSING_ID_COLUMN",
              "Entity " + entity.entityName() + " has no primary key columns; skipping."));
      return null;
    }
    List<String> resolved = new ArrayList<>(entity.idColumns().size());
    for (String rawId : entity.idColumns()) {
      ColumnMetadata idMeta = tableMeta.findColumn(rawId);
      if (idMeta == null) {
        notices.add(
            new Notice(
                "SKIPPED",
                entity.entityName(),
                "MISSING_COLUMN",
                "Primary key column '"
                    + rawId
                    + "' on "
                    + schema
                    + "."
                    + entity.table()
                    + " was not found in information_schema.columns; skipping entity."));
        return null;
      }
      resolved.add(idMeta.name());
    }
    return resolved;
  }

  private static long executeCount(Connection conn, Probe probe, int timeoutSeconds)
      throws SQLException {
    String sql = SqlGuard.check(probe.countSql());
    try (PreparedStatement stmt = conn.prepareStatement(sql)) {
      stmt.setQueryTimeout(timeoutSeconds);
      bindParams(conn, stmt, probe.predicateParams());
      try (ResultSet rs = stmt.executeQuery()) {
        return rs.next() ? rs.getLong(1) : 0L;
      }
    }
  }

  private static List<Finding> executeSamples(
      Connection conn,
      Probe probe,
      Rule rule,
      EntityMapping entity,
      ColumnMapping col,
      String schema,
      String table,
      String dbColumnName,
      RuleContext ruleContext,
      int timeoutSeconds)
      throws SQLException {
    String sql = SqlGuard.check(probe.sampleSql());
    List<Finding> results = new ArrayList<>();
    try (PreparedStatement stmt = conn.prepareStatement(sql)) {
      stmt.setQueryTimeout(timeoutSeconds);
      int nextIndex = bindParams(conn, stmt, probe.predicateParams());
      stmt.setInt(nextIndex, ruleContext.maxFindingsPerRule());

      try (ResultSet rs = stmt.executeQuery()) {
        while (rs.next()) {
          Map<String, Object> rowId = new LinkedHashMap<>();
          for (String idCol : probe.idColumns()) {
            rowId.put(idCol, rs.getObject(idCol));
          }

          String observedValue = null;
          if (probe.observeColumnValue()) {
            String rawObserved = rs.getString("observed_value");
            observedValue = sanitizeObservedValue(rawObserved, ruleContext.redactValues());
          }

          String message = rule.formatMessage(entity, col, observedValue);
          String suggestedSql = rule.suggestedSql(schema, table, dbColumnName, col, observedValue);
          String hint = rule.hint(entity, col);

          results.add(
              new Finding(
                  rule.id(),
                  rule.severity(),
                  entity.entityName(),
                  schema,
                  table,
                  dbColumnName,
                  col.attributePath(),
                  rowId,
                  observedValue,
                  message,
                  suggestedSql,
                  hint));
        }
      }
    }
    return results;
  }

  private static int bindParams(Connection conn, PreparedStatement stmt, List<SqlParam> params)
      throws SQLException {
    int index = 1;
    for (SqlParam param : params) {
      param.bind(conn, stmt, index++);
    }
    return index;
  }

  private static String sanitizeObservedValue(String raw, boolean redact) {
    if (redact) {
      return REDACTED_MARKER;
    }
    if (raw == null) {
      return null;
    }
    if (raw.length() <= MAX_OBSERVED_VALUE_LENGTH) {
      return raw;
    }
    return raw.substring(0, MAX_OBSERVED_VALUE_LENGTH - 3) + "...";
  }

  private TableMetadata inspectTableCached(
      Connection conn,
      SchemaIntrospector introspector,
      String schema,
      String table,
      Map<String, TableMetadata> cache)
      throws SQLException {
    String key = schema + "." + table;
    TableMetadata cached = cache.get(key);
    if (cached != null) {
      return cached;
    }
    TableMetadata inspected = introspector.inspectTable(conn, schema, table);
    cache.put(key, inspected);
    return inspected;
  }

  private static String nonNull(String value, String fallback) {
    return value == null || value.isBlank() ? fallback : value;
  }

  private record DbExecutionOutcome(
      String dbProduct,
      String dbVersion,
      String resolvedSchema,
      int entitiesScanned,
      int columnsScanned) {}
}
