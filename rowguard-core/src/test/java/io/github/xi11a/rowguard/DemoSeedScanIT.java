package io.github.xi11a.rowguard;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.xi11a.rowguard.model.ColumnSummary;
import io.github.xi11a.rowguard.model.Finding;
import io.github.xi11a.rowguard.model.ScanResult;
import io.github.xi11a.rowguard.model.Severity;
import io.github.xi11a.rowguard.rule.Rules;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

@Testcontainers
class DemoSeedScanIT {

  @Container
  static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer("postgres:16-alpine")
          .withDatabaseName("rowguard_demo")
          .withUsername("rowguard_admin")
          .withPassword("rowguard_admin")
          .withCopyFileToContainer(
              MountableFile.forHostPath(resolveDemoSeedSql()),
              "/docker-entrypoint-initdb.d/01-seed.sql");

  @Test
  void scansDemoSeedAsReadOnlyRoleAndMatchesExact18RowAcceptanceTable() {
    PGSimpleDataSource dataSource = readOnlyDataSource();

    ScanResult result =
        RowGuard.builder()
            .scanPaths(List.of(resolveDemoClassesDir()))
            .dataSource(dataSource)
            .schema("public")
            .rules(Rules.all())
            .maxFindingsPerRule(100)
            .build()
            .scan();

    assertThat(result.notices()).isEmpty();
    assertThat(result.hasFindingsAtOrAbove(Severity.ERROR)).isTrue();
    assertThat(result.hasFindingsAtOrAbove(Severity.WARNING)).isTrue();
    assertThat(result.meta().entitiesScanned()).isEqualTo(3);
    assertThat(result.meta().valuesRedacted()).isFalse();

    Map<String, Long> countsByRuleAndColumn =
        result.summaries().stream()
            .collect(
                Collectors.toMap(
                    s -> s.ruleId() + ":" + s.table() + "." + s.column(),
                    ColumnSummary::totalBadRows));

    assertThat(countsByRuleAndColumn)
        .containsExactlyInAnyOrderEntriesOf(
            Map.of(
                "RG001:employees.status", 4L,
                "RG002:leave_requests.type", 3L,
                "RG003:employees.grade", 2L,
                "RG003:leave_requests.approved", 4L,
                "RG004:leave_requests.reason", 3L,
                "RG005:employees.bio", 2L));

    long total = result.summaries().stream().mapToLong(ColumnSummary::totalBadRows).sum();
    assertThat(total).isEqualTo(18L);
    assertThat(result.findings()).hasSize(18);

    List<Finding> statusFindings =
        result.findings().stream()
            .filter(f -> "RG001".equals(f.ruleId()) && "status".equals(f.column()))
            .toList();
    assertThat(statusFindings)
        .extracting(Finding::observedValue)
        .containsExactlyInAnyOrder("ON_SABBATICAL", "ON_SABBATICAL", "ON_SABBATICAL", "active");

    List<Finding> bioFindings =
        result.findings().stream()
            .filter(f -> "RG005".equals(f.ruleId()) && "bio".equals(f.column()))
            .toList();
    assertThat(bioFindings).hasSize(2).allSatisfy(f -> assertThat(f.observedValue()).hasSize(80));
  }

  @Test
  void assumeDefaultLengthFlags300CharNotesColumnAsOneExtraFinding() {
    PGSimpleDataSource dataSource = readOnlyDataSource();

    ScanResult result =
        RowGuard.builder()
            .scanPaths(List.of(resolveDemoClassesDir()))
            .dataSource(dataSource)
            .schema("public")
            .rules(Rules.all())
            .assumeDefaultLength(true)
            .build()
            .scan();

    Map<String, Long> countsByRuleAndColumn =
        result.summaries().stream()
            .collect(
                Collectors.toMap(
                    s -> s.ruleId() + ":" + s.table() + "." + s.column(),
                    ColumnSummary::totalBadRows));

    assertThat(countsByRuleAndColumn).containsEntry("RG005:employees.notes", 1L);
    long total = result.summaries().stream().mapToLong(ColumnSummary::totalBadRows).sum();
    assertThat(total).isEqualTo(19L);
  }

  @Test
  void redactsObservedValuesAcrossAllRulesWhileKeepingRowIds() {
    PGSimpleDataSource dataSource = readOnlyDataSource();

    ScanResult result =
        RowGuard.builder()
            .scanPaths(List.of(resolveDemoClassesDir()))
            .dataSource(dataSource)
            .schema("public")
            .rules(Rules.all())
            .redactValues(true)
            .build()
            .scan();

    assertThat(result.meta().valuesRedacted()).isTrue();
    assertThat(result.findings()).hasSize(18);
    assertThat(result.findings())
        .allSatisfy(f -> {
          assertThat(f.rowId()).containsKey("id");
          if ("RG003".equals(f.ruleId()) || "RG004".equals(f.ruleId())) {
            assertThat(f.observedValue()).isNull();
          } else {
            assertThat(f.observedValue()).isEqualTo("«redacted»");
          }
          assertThat(f.message()).doesNotContain("ON_SABBATICAL").doesNotContain("Senior platform");
        });
  }

  private static PGSimpleDataSource readOnlyDataSource() {
    PGSimpleDataSource dataSource = new PGSimpleDataSource();
    dataSource.setUrl(POSTGRES.getJdbcUrl());
    dataSource.setUser("rowguard_ro");
    dataSource.setPassword("rowguard_ro");
    return dataSource;
  }

  private static Path resolveDemoSeedSql() {
    Path fromModule = Path.of("../rowguard-demo/seed.sql").toAbsolutePath().normalize();
    if (Files.isRegularFile(fromModule)) {
      return fromModule;
    }
    return Path.of("rowguard-demo/seed.sql").toAbsolutePath().normalize();
  }

  private static Path resolveDemoClassesDir() {
    Path fromModule = Path.of("../rowguard-demo/target/classes").toAbsolutePath().normalize();
    if (Files.isDirectory(fromModule)) {
      return fromModule;
    }
    return Path.of("rowguard-demo/target/classes").toAbsolutePath().normalize();
  }
}
