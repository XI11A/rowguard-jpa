package io.github.xi11a.rowguard.junit;

import io.github.xi11a.rowguard.RowGuard;
import io.github.xi11a.rowguard.mapping.NamingStrategyOption;
import io.github.xi11a.rowguard.model.ScanResult;
import io.github.xi11a.rowguard.model.Severity;
import io.github.xi11a.rowguard.report.ConsoleReporter;
import io.github.xi11a.rowguard.report.ConsoleReporter.AnsiMode;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.metamodel.ManagedType;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import javax.sql.DataSource;
import org.junit.jupiter.api.Assertions;

/**
 * JUnit 5 assertions for verifying that a {@link DataSource} contains no rows violating the JPA
 * mappings registered on an {@link EntityManagerFactory}.
 */
public final class RowGuardAssertions {

  private static final String HIBERNATE_DEFAULT_SCHEMA = "hibernate.default_schema";
  private static final String HIBERNATE_PHYSICAL_NAMING_STRATEGY =
      "hibernate.physical_naming_strategy";

  private RowGuardAssertions() {}

  /**
   * Scans the database using all managed JPA classes from {@code entityManagerFactory} and fails
   * the test if any bad rows (severity {@link Severity#WARNING} or {@link Severity#ERROR}) are
   * found.
   *
   * @param entityManagerFactory initialized JPA entity manager factory
   * @param dataSource target database data source (a read-only role is recommended)
   */
  public static void assertNoBadRows(
      EntityManagerFactory entityManagerFactory, DataSource dataSource) {
    assertNoBadRows(entityManagerFactory, dataSource, Severity.WARNING, null);
  }

  /**
   * Scans the database using all managed JPA classes from {@code entityManagerFactory} and fails if
   * findings meet or exceed {@code failOn}.
   *
   * @param entityManagerFactory initialized JPA entity manager factory
   * @param dataSource target database data source
   * @param failOn minimum severity that fails the assertion
   */
  public static void assertNoBadRows(
      EntityManagerFactory entityManagerFactory, DataSource dataSource, Severity failOn) {
    assertNoBadRows(entityManagerFactory, dataSource, failOn, null);
  }

  /**
   * Scans the database using all managed JPA classes from {@code entityManagerFactory}, optionally
   * enabling opt-in rules such as {@code RG010}, and fails on findings of {@link Severity#WARNING}
   * or higher.
   *
   * @param entityManagerFactory initialized JPA entity manager factory
   * @param dataSource target database data source
   * @param includeOptInRules when {@code true}, also runs opt-in rules such as {@code RG010}
   */
  public static void assertNoBadRows(
      EntityManagerFactory entityManagerFactory, DataSource dataSource, boolean includeOptInRules) {
    assertNoBadRows(entityManagerFactory, dataSource, Severity.WARNING, includeOptInRules);
  }

  /**
   * Scans the database using all managed JPA classes from {@code entityManagerFactory}, optionally
   * enabling opt-in rules such as {@code RG010}, and fails when findings meet or exceed {@code
   * failOn}.
   *
   * @param entityManagerFactory initialized JPA entity manager factory
   * @param dataSource target database data source
   * @param failOn minimum severity that fails the assertion
   * @param includeOptInRules when {@code true}, also runs opt-in rules such as {@code RG010}
   */
  public static void assertNoBadRows(
      EntityManagerFactory entityManagerFactory,
      DataSource dataSource,
      Severity failOn,
      boolean includeOptInRules) {
    assertNoBadRows(
        entityManagerFactory,
        dataSource,
        failOn,
        builder -> builder.includeOptInRules(includeOptInRules));
  }

  /**
   * Scans rows where {@code watermarkColumn >= changedSince} and fails on findings of {@link
   * Severity#WARNING} or higher.
   *
   * @param entityManagerFactory initialized JPA entity manager factory
   * @param dataSource target database data source
   * @param changedSince inclusive UTC cutoff timestamp
   * @param watermarkColumn temporal watermark column name
   */
  public static void assertNoBadRows(
      EntityManagerFactory entityManagerFactory,
      DataSource dataSource,
      Instant changedSince,
      String watermarkColumn) {
    assertNoBadRows(
        entityManagerFactory, dataSource, Severity.WARNING, changedSince, watermarkColumn);
  }

  /**
   * Scans rows where {@code watermarkColumn >= changedSince} and fails when findings meet or exceed
   * {@code failOn}.
   *
   * @param entityManagerFactory initialized JPA entity manager factory
   * @param dataSource target database data source
   * @param failOn minimum severity that fails the assertion
   * @param changedSince inclusive UTC cutoff timestamp
   * @param watermarkColumn temporal watermark column name
   */
  public static void assertNoBadRows(
      EntityManagerFactory entityManagerFactory,
      DataSource dataSource,
      Severity failOn,
      Instant changedSince,
      String watermarkColumn) {
    Objects.requireNonNull(changedSince, "changedSince must not be null");
    Objects.requireNonNull(watermarkColumn, "watermarkColumn must not be null");
    assertNoBadRows(
        entityManagerFactory,
        dataSource,
        failOn,
        builder -> builder.changedSince(changedSince).watermarkColumn(watermarkColumn));
  }

  /**
   * Scans the database using managed JPA classes from {@code entityManagerFactory} with custom
   * {@link RowGuard.Builder} configuration and fails on any bad row ({@link Severity#WARNING} or
   * higher).
   *
   * @param entityManagerFactory initialized JPA entity manager factory
   * @param dataSource target database data source
   * @param customizer builder customizer for rules, exclusions, redaction, or timeouts
   */
  public static void assertNoBadRows(
      EntityManagerFactory entityManagerFactory,
      DataSource dataSource,
      Consumer<RowGuard.Builder> customizer) {
    assertNoBadRows(entityManagerFactory, dataSource, Severity.WARNING, customizer);
  }

  /**
   * Scans the database using managed JPA classes from {@code entityManagerFactory} with custom
   * {@link RowGuard.Builder} configuration and fails when findings meet or exceed {@code failOn}.
   *
   * @param entityManagerFactory initialized JPA entity manager factory
   * @param dataSource target database data source
   * @param failOn minimum severity that fails the assertion
   * @param customizer optional builder customizer
   */
  public static void assertNoBadRows(
      EntityManagerFactory entityManagerFactory,
      DataSource dataSource,
      Severity failOn,
      Consumer<RowGuard.Builder> customizer) {
    Objects.requireNonNull(failOn, "failOn must not be null");
    RowGuard guard = buildGuard(entityManagerFactory, dataSource, customizer).build();
    assertNoBadRows(guard, failOn);
  }

  /**
   * Executes {@code guard} and fails the test if any bad rows ({@link Severity#WARNING} or higher)
   * are detected.
   *
   * @param guard configured {@link RowGuard} instance
   */
  public static void assertNoBadRows(RowGuard guard) {
    assertNoBadRows(guard, Severity.WARNING);
  }

  /**
   * Executes {@code guard} and fails the test if any findings meet or exceed {@code failOn}.
   *
   * @param guard configured {@link RowGuard} instance
   * @param failOn minimum severity that fails the assertion
   */
  public static void assertNoBadRows(RowGuard guard, Severity failOn) {
    Objects.requireNonNull(guard, "guard must not be null");
    Objects.requireNonNull(failOn, "failOn must not be null");
    ScanResult result = guard.scan();
    assertClean(result, failOn);
  }

  static RowGuard.Builder buildGuard(
      EntityManagerFactory entityManagerFactory,
      DataSource dataSource,
      Consumer<RowGuard.Builder> customizer) {
    Objects.requireNonNull(entityManagerFactory, "entityManagerFactory must not be null");
    Objects.requireNonNull(dataSource, "dataSource must not be null");

    List<Class<?>> managedClasses = extractManagedClasses(entityManagerFactory);
    RowGuard.Builder builder =
        RowGuard.builder().entityClasses(managedClasses).dataSource(dataSource);

    Map<String, Object> properties = entityManagerFactory.getProperties();
    if (properties != null) {
      Object schemaProp = properties.get(HIBERNATE_DEFAULT_SCHEMA);
      if (schemaProp instanceof String schema && !schema.isBlank()) {
        builder.schema(schema.trim());
      }
      Object namingProp = properties.get(HIBERNATE_PHYSICAL_NAMING_STRATEGY);
      if (namingProp instanceof String strategy && !strategy.isBlank()) {
        builder.namingStrategy(NamingStrategyOption.parse(strategy));
      } else if (namingProp != null) {
        builder.namingStrategy(NamingStrategyOption.custom(namingProp.getClass().getName()));
      }
    }

    if (customizer != null) {
      customizer.accept(builder);
    }
    return builder;
  }

  static List<Class<?>> extractManagedClasses(EntityManagerFactory entityManagerFactory) {
    List<Class<?>> classes =
        entityManagerFactory.getMetamodel().getManagedTypes().stream()
            .<Class<?>>map(ManagedType::getJavaType)
            .filter(Objects::nonNull)
            .distinct()
            .sorted(Comparator.comparing(Class::getName))
            .toList();
    if (classes.isEmpty()) {
      throw new IllegalStateException(
          "EntityManagerFactory metamodel contains no managed Java classes");
    }
    return classes;
  }

  static void assertClean(ScanResult result, Severity failOn) {
    if (result.hasFindingsAtOrAbove(failOn)) {
      String report = new ConsoleReporter(AnsiMode.NEVER, false, false, List.of()).format(result);
      Assertions.fail(
          "RowGuard detected JPA/database data mismatches (threshold: "
              + failOn
              + "):"
              + System.lineSeparator()
              + report);
    }
  }
}
