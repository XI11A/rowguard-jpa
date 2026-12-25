package io.github.xi11a.rowguard.spring;

import io.github.xi11a.rowguard.RowGuard;
import io.github.xi11a.rowguard.mapping.NamingStrategyOption;
import io.github.xi11a.rowguard.model.ScanResult;
import io.github.xi11a.rowguard.rule.Rule;
import io.github.xi11a.rowguard.rule.Rules;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.metamodel.EntityType;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import javax.sql.DataSource;

/**
 * Thread-safe, strictly read-only scanner service wired from Spring's {@link EntityManagerFactory},
 * {@link DataSource}, and {@link RowGuardProperties}.
 */
public class RowGuardScanner {

  private final EntityManagerFactory entityManagerFactory;
  private final DataSource dataSource;
  private final RowGuardProperties properties;
  private final Clock clock;

  private volatile ScanResult cachedResult;
  private volatile Instant cachedAt;

  /** Creates a scanner using the system UTC clock. */
  public RowGuardScanner(
      EntityManagerFactory entityManagerFactory,
      DataSource dataSource,
      RowGuardProperties properties) {
    this(entityManagerFactory, dataSource, properties, Clock.systemUTC());
  }

  RowGuardScanner(
      EntityManagerFactory entityManagerFactory,
      DataSource dataSource,
      RowGuardProperties properties,
      Clock clock) {
    this.entityManagerFactory =
        Objects.requireNonNull(entityManagerFactory, "entityManagerFactory must not be null");
    this.dataSource = Objects.requireNonNull(dataSource, "dataSource must not be null");
    this.properties = Objects.requireNonNull(properties, "properties must not be null");
    this.clock = Objects.requireNonNull(clock, "clock must not be null");
  }

  /**
   * Returns a cached {@link ScanResult} if still within {@link RowGuardProperties#getCacheTtl()},
   * or executes a fresh read-only scan.
   *
   * @return scan result
   */
  public ScanResult scan() {
    Duration ttl = properties.getCacheTtl();
    if (ttl != null && !ttl.isZero() && !ttl.isNegative()) {
      ScanResult snapshot = cachedResult;
      Instant snapshotTime = cachedAt;
      if (snapshot != null && snapshotTime != null) {
        if (Duration.between(snapshotTime, clock.instant()).compareTo(ttl) < 0) {
          return snapshot;
        }
      }
      synchronized (this) {
        snapshot = cachedResult;
        snapshotTime = cachedAt;
        if (snapshot != null
            && snapshotTime != null
            && Duration.between(snapshotTime, clock.instant()).compareTo(ttl) < 0) {
          return snapshot;
        }
        ScanResult fresh = executeScan();
        cachedResult = fresh;
        cachedAt = clock.instant();
        return fresh;
      }
    }
    return executeScan();
  }

  private ScanResult executeScan() {
    List<Class<?>> entityClasses =
        entityManagerFactory.getMetamodel().getEntities().stream()
            .<Class<?>>map(EntityType::getJavaType)
            .filter(Objects::nonNull)
            .sorted(Comparator.comparing(Class::getName))
            .toList();

    List<Rule> resolvedRules = resolveRules(properties.getRules());
    RowGuard.Builder builder =
        RowGuard.builder()
            .entityClasses(entityClasses)
            .dataSource(dataSource)
            .schema(properties.getSchema())
            .namingStrategy(NamingStrategyOption.parse(properties.getNamingStrategy()))
            .rules(resolvedRules)
            .includeOptInRules(properties.isIncludeOptIn())
            .maxFindingsPerRule(properties.getMaxFindingsPerRule())
            .statementTimeoutSeconds(properties.getStatementTimeoutSeconds())
            .assumeDefaultLength(properties.isAssumeDefaultLength())
            .redactValues(properties.isRedactValues());

    if (properties.getChangedSince() != null && !properties.getChangedSince().isBlank()) {
      builder.changedSince(Instant.parse(properties.getChangedSince().trim()));
      if (properties.getWatermarkColumn() != null && !properties.getWatermarkColumn().isBlank()) {
        builder.watermarkColumn(properties.getWatermarkColumn());
      }
      for (Map.Entry<String, String> entry : properties.getTableWatermarkColumns().entrySet()) {
        builder.watermarkColumn(entry.getKey(), entry.getValue());
      }
    }
    for (Map.Entry<String, String> entry : properties.getHibernateProperties().entrySet()) {
      builder.hibernateProperty(entry.getKey(), entry.getValue());
    }
    for (String glob : properties.getExcludeEntities()) {
      builder.excludeEntity(glob);
    }
    for (String glob : properties.getExcludeTables()) {
      builder.excludeTable(glob);
    }
    for (String glob : properties.getExcludeColumns()) {
      builder.excludeColumn(glob);
    }

    return builder.build().scan();
  }

  private static List<Rule> resolveRules(List<String> configured) {
    if (configured == null || configured.isEmpty()) {
      return Rules.defaults();
    }
    if (configured.size() == 1) {
      String single = configured.get(0).trim();
      if ("default".equalsIgnoreCase(single)) {
        return Rules.defaults();
      }
      if ("all".equalsIgnoreCase(single)) {
        return Rules.all();
      }
    }
    return Rules.byIds(configured);
  }
}
