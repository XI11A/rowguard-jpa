package io.github.xi11a.rowguard.report;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.xi11a.rowguard.model.ColumnSummary;
import io.github.xi11a.rowguard.model.Finding;
import io.github.xi11a.rowguard.model.Meta;
import io.github.xi11a.rowguard.model.Notice;
import io.github.xi11a.rowguard.model.ScanResult;
import io.github.xi11a.rowguard.model.Severity;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JsonReporterTest {

  @TempDir Path tempDir;

  @Test
  void formatsScanResultWithContractFieldsAndIsoUtcInstants() {
    ScanResult result = sampleResult(true);
    String json = new JsonReporter().format(result);

    assertThat(json)
        .contains("\"toolVersion\" : \"0.1.0-SNAPSHOT\"")
        .contains("\"startedAt\" : \"2026-01-15T10:20:30Z\"")
        .contains("\"finishedAt\" : \"2026-01-15T10:20:31.500Z\"")
        .contains("\"durationMs\" : 1500")
        .contains("\"valuesRedacted\" : true")
        .contains("\"ruleId\" : \"RG001\"")
        .contains("\"severity\" : \"ERROR\"")
        .contains("\"observedValue\" : \"[REDACTED]\"")
        .contains("\"totalBadRows\" : 4")
        .contains("\"sampledRows\" : 1")
        .contains("\"code\" : \"CONVERTER_SKIPPED\"");
  }

  @Test
  void writesFormattedJsonFileCreatingParentDirectories() throws IOException {
    Path output = tempDir.resolve("nested/reports/scan.json");
    JsonReporter reporter = new JsonReporter();
    ScanResult result = sampleResult(false);

    reporter.write(result, output);

    assertThat(Files.exists(output)).isTrue();
    assertThat(Files.readString(output)).isEqualTo(reporter.format(result));
  }

  @Test
  void normalizesOnlyVolatileMetaFieldsForGoldenComparison() {
    ScanResult original = sampleResult(false);
    ScanResult normalized = JsonReporter.normalizeForGolden(original);

    assertThat(normalized.meta().toolVersion()).isEqualTo("NORMALIZED");
    assertThat(normalized.meta().startedAt()).isEqualTo(Instant.EPOCH);
    assertThat(normalized.meta().finishedAt()).isEqualTo(Instant.EPOCH);
    assertThat(normalized.meta().durationMs()).isZero();
    assertThat(normalized.meta().databaseVersion()).isEqualTo("NORMALIZED");

    assertThat(normalized.meta().databaseProduct()).isEqualTo("PostgreSQL");
    assertThat(normalized.meta().schema()).isEqualTo("public");
    assertThat(normalized.meta().entitiesScanned()).isEqualTo(3);
    assertThat(normalized.meta().columnsScanned()).isEqualTo(12);
    assertThat(normalized.meta().rulesEnabled()).containsExactly("RG001", "RG002");
    assertThat(normalized.summaries()).isEqualTo(original.summaries());
    assertThat(normalized.findings()).isEqualTo(original.findings());
    assertThat(normalized.notices()).isEqualTo(original.notices());
  }

  private static ScanResult sampleResult(boolean redacted) {
    Meta meta =
        new Meta(
            "0.1.0-SNAPSHOT",
            Instant.parse("2026-01-15T10:20:30Z"),
            Instant.parse("2026-01-15T10:20:31.500Z"),
            1500L,
            "PostgreSQL",
            "16.4",
            "public",
            3,
            12,
            List.of("RG001", "RG002"),
            redacted);
    ColumnSummary summary = new ColumnSummary("Employee", "employees", "status", "RG001", 4L, 1);
    Finding finding =
        new Finding(
            "RG001",
            Severity.ERROR,
            "Employee",
            "public",
            "employees",
            "status",
            "status",
            Map.of("id", 10L),
            redacted ? "[REDACTED]" : "LEGACY_X",
            "Value 'LEGACY_X' is not in enum EmploymentStatus",
            "SELECT \"id\", \"status\" FROM \"public\".\"employees\" WHERE \"id\" = 10;",
            "Map the legacy value or update the rows.");
    Notice notice =
        new Notice(
            "WARN",
            "Employee",
            "CONVERTER_SKIPPED",
            "Skipped column employees.secret with @Convert");
    return new ScanResult(meta, List.of(summary), List.of(finding), List.of(notice));
  }
}
