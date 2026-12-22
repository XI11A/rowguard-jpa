package io.github.xi11a.rowguard.report;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.xi11a.rowguard.model.ColumnSummary;
import io.github.xi11a.rowguard.model.Finding;
import io.github.xi11a.rowguard.model.Meta;
import io.github.xi11a.rowguard.model.Notice;
import io.github.xi11a.rowguard.model.ScanResult;
import io.github.xi11a.rowguard.model.Severity;
import io.github.xi11a.rowguard.report.ConsoleReporter.AnsiMode;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ConsoleReporterTest {

  @Test
  void formatsPlainAsciiTableVerdictNoticesAndReportPaths() {
    ConsoleReporter reporter =
        new ConsoleReporter(
            AnsiMode.NEVER,
            false,
            false,
            List.of(Path.of("target/report.json"), Path.of("target/report.html")));

    String output = reporter.format(resultWithFindings(Severity.ERROR));

    assertThat(output)
        .contains("RULE")
        .contains("ENTITY.COLUMN")
        .contains("BAD ROWS")
        .contains("EXAMPLE ROW ID")
        .contains("RG001")
        .contains("Employee.status")
        .contains("4")
        .contains("id=10")
        .contains("CONVERTER_SKIPPED")
        .contains("FAIL: 4 bad row(s) across 1 column check(s)")
        .contains("target/report.json")
        .contains("target/report.html")
        .doesNotContain("\u001B[");
  }

  @Test
  void formatsCleanScanAndQuietMode() {
    ScanResult clean = new ScanResult(meta(), List.of(), List.of(), List.of());

    String normalOutput =
        new ConsoleReporter(AnsiMode.NEVER, false, false, List.of()).format(clean);
    String quietOutput = new ConsoleReporter(AnsiMode.NEVER, true, false, List.of()).format(clean);

    assertThat(normalOutput).contains("No mapping violations found.").contains("PASS: 0 bad rows");
    assertThat(quietOutput).isEqualTo("PASS: 0 bad rows" + System.lineSeparator());
  }

  @Test
  void disablesAnsiInAutoModeWhenNotTtyOrNoColorSet() {
    ConsoleReporter ttyNoColor =
        new ConsoleReporter(
            AnsiMode.AUTO,
            false,
            false,
            List.of(),
            key -> "NO_COLOR".equals(key) ? "1" : null,
            () -> true);
    ConsoleReporter nonTty =
        new ConsoleReporter(AnsiMode.AUTO, false, false, List.of(), key -> null, () -> false);
    ConsoleReporter ttyWithColor =
        new ConsoleReporter(AnsiMode.AUTO, false, false, List.of(), key -> null, () -> true);

    assertThat(ttyNoColor.shouldUseColor()).isFalse();
    assertThat(nonTty.shouldUseColor()).isFalse();
    assertThat(ttyWithColor.shouldUseColor()).isTrue();
    assertThat(ttyWithColor.format(resultWithFindings(Severity.WARNING)))
        .contains("\u001B[")
        .contains("WARN");
  }

  @Test
  void verboseModePrintsSampleFindingsAndPrintsToGivenStream() {
    ByteArrayOutputStream buffer = new ByteArrayOutputStream();
    PrintStream stream = new PrintStream(buffer, true, StandardCharsets.UTF_8);
    ConsoleReporter reporter = new ConsoleReporter(AnsiMode.NEVER, false, true, List.of());

    reporter.print(resultWithFindings(Severity.ERROR), stream);

    String output = buffer.toString(StandardCharsets.UTF_8);
    assertThat(output)
        .contains("Database: PostgreSQL 16.4")
        .contains("Sample findings:")
        .contains("observed=LEGACY_X")
        .contains("SELECT \"id\", \"status\" FROM \"public\".\"employees\"");
  }

  private static Meta meta() {
    return new Meta(
        "0.1.0-SNAPSHOT",
        Instant.parse("2026-01-15T10:20:30Z"),
        Instant.parse("2026-01-15T10:20:31Z"),
        1000L,
        "PostgreSQL",
        "16.4",
        "public",
        3,
        10,
        List.of("RG001", "RG002"),
        false);
  }

  private static ScanResult resultWithFindings(Severity severity) {
    ColumnSummary summary = new ColumnSummary("Employee", "employees", "status", "RG001", 4L, 1);
    Finding finding =
        new Finding(
            "RG001",
            severity,
            "Employee",
            "public",
            "employees",
            "status",
            "status",
            Map.of("id", 10L),
            "LEGACY_X",
            "Unexpected enum value",
            "SELECT \"id\", \"status\" FROM \"public\".\"employees\" WHERE \"id\" = 10;",
            "Update invalid rows.");
    Notice notice = new Notice("WARN", "Employee", "CONVERTER_SKIPPED", "Skipped converter column");
    return new ScanResult(meta(), List.of(summary), List.of(finding), List.of(notice));
  }
}
