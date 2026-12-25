package io.github.xi11a.rowguard;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.xi11a.rowguard.model.ColumnSummary;
import io.github.xi11a.rowguard.model.ScanResult;
import io.github.xi11a.rowguard.report.HtmlReporter;
import io.github.xi11a.rowguard.report.JsonReporter;
import io.github.xi11a.rowguard.rule.Rules;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

@Testcontainers
class GoldenReportIT {

  @Container
  static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer("postgres:16-alpine")
          .withDatabaseName("rowguard_demo")
          .withUsername("rowguard_admin")
          .withPassword("rowguard_admin")
          .withCopyFileToContainer(
              MountableFile.forHostPath(resolveRepoFile("rowguard-demo/seed.sql")),
              "/docker-entrypoint-initdb.d/01-seed.sql");

  @Test
  void demoScanMatchesGoldenSampleResultJsonAfterNormalizingVolatileFields() throws IOException {
    PGSimpleDataSource dataSource = new PGSimpleDataSource();
    dataSource.setUrl(POSTGRES.getJdbcUrl());
    dataSource.setUser("rowguard_ro");
    dataSource.setPassword("rowguard_ro");

    ScanResult result =
        RowGuard.builder()
            .scanPaths(List.of(resolveRepoFile("rowguard-demo/target/classes")))
            .dataSource(dataSource)
            .schema("public")
            .rules(Rules.defaults())
            .maxFindingsPerRule(100)
            .build()
            .scan();

    long totalBadRows = result.summaries().stream().mapToLong(ColumnSummary::totalBadRows).sum();
    assertThat(totalBadRows).isEqualTo(18L);

    ScanResult normalized = JsonReporter.normalizeForGolden(result);
    String actualJson = new JsonReporter().format(normalized);

    Path goldenPath = resolveRepoFile("docs/assets/sample-result.json");
    if (Boolean.getBoolean("rowguard.updateGolden")) {
      Path parent = goldenPath.getParent();
      if (parent != null) {
        Files.createDirectories(parent);
      }
      Files.writeString(goldenPath, actualJson, StandardCharsets.UTF_8);
    }

    assertThat(goldenPath).exists();
    String expectedJson = Files.readString(goldenPath, StandardCharsets.UTF_8);
    assertThat(actualJson).isEqualTo(expectedJson);

    String html = new HtmlReporter().format(normalized);
    assertThat(html)
        .contains("rowguard-jpa Scan Report")
        .contains("<style")
        .contains("<script type=\"module\"")
        .contains("<script id=\"rowguard-data\" type=\"application/json\">");
    assertThat(html).contains("\"RG001\"").contains("\"RG005\"");
  }

  private static Path resolveRepoFile(String relativePath) {
    Path repoRoot =
        Files.isDirectory(Path.of("../rowguard-demo"))
            ? Path.of("..").toAbsolutePath().normalize()
            : Path.of(".").toAbsolutePath().normalize();
    return repoRoot.resolve(relativePath).normalize();
  }
}
