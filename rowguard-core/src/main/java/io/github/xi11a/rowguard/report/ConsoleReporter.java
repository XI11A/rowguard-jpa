package io.github.xi11a.rowguard.report;

import io.github.xi11a.rowguard.model.ColumnSummary;
import io.github.xi11a.rowguard.model.Finding;
import io.github.xi11a.rowguard.model.Notice;
import io.github.xi11a.rowguard.model.ScanResult;
import io.github.xi11a.rowguard.model.Severity;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Formats {@link ScanResult} output as a concise plain-ASCII console report with optional ANSI
 * color highlighting.
 */
public final class ConsoleReporter implements Reporter {

  private static final String ANSI_RESET = "\u001B[0m";
  private static final String ANSI_RED = "\u001B[31m";
  private static final String ANSI_GREEN = "\u001B[32m";
  private static final String ANSI_YELLOW = "\u001B[33m";
  private static final String ANSI_BOLD = "\u001B[1m";

  /** Controls whether ANSI color escape sequences are emitted in console output. */
  public enum AnsiMode {
    /** Enable colors only when connected to a TTY and {@code NO_COLOR} is not set. */
    AUTO,
    /** Always emit ANSI colors. */
    ALWAYS,
    /** Never emit ANSI colors. */
    NEVER
  }

  private final AnsiMode ansiMode;
  private final boolean quiet;
  private final boolean verbose;
  private final List<Path> reportPaths;
  private final Function<String, String> envLookup;
  private final BooleanSupplier ttyDetector;

  /** Creates a default console reporter using {@link AnsiMode#AUTO}. */
  public ConsoleReporter() {
    this(AnsiMode.AUTO, false, false, List.of());
  }

  /**
   * Creates a console reporter with explicit formatting options.
   *
   * @param ansiMode ANSI color mode
   * @param quiet suppress summary metadata and extra details
   * @param verbose include detailed sample findings and metadata
   * @param reportPaths paths of generated report files to list in the output
   */
  public ConsoleReporter(
      AnsiMode ansiMode, boolean quiet, boolean verbose, List<Path> reportPaths) {
    this(ansiMode, quiet, verbose, reportPaths, System::getenv, () -> System.console() != null);
  }

  ConsoleReporter(
      AnsiMode ansiMode,
      boolean quiet,
      boolean verbose,
      List<Path> reportPaths,
      Function<String, String> envLookup,
      BooleanSupplier ttyDetector) {
    this.ansiMode = Objects.requireNonNull(ansiMode, "ansiMode");
    this.quiet = quiet;
    this.verbose = verbose;
    this.reportPaths = List.copyOf(Objects.requireNonNull(reportPaths, "reportPaths"));
    this.envLookup = Objects.requireNonNull(envLookup, "envLookup");
    this.ttyDetector = Objects.requireNonNull(ttyDetector, "ttyDetector");
  }

  @Override
  public String format(ScanResult result) {
    Objects.requireNonNull(result, "result");
    boolean useColor = shouldUseColor();
    StringBuilder out = new StringBuilder();

    if (!quiet) {
      out.append(
              String.format(
                  "rowguard-jpa scan | schema=%s | entities=%d | columns=%d | duration=%dms%n",
                  result.meta().schema(),
                  result.meta().entitiesScanned(),
                  result.meta().columnsScanned(),
                  result.meta().durationMs()))
          .append(System.lineSeparator());
      if (verbose) {
        out.append(
            String.format(
                "Database: %s %s | Rules: %s | Redacted: %s%n%n",
                result.meta().databaseProduct(),
                result.meta().databaseVersion(),
                String.join(", ", result.meta().rulesEnabled()),
                result.meta().valuesRedacted()));
      }
    }

    if (!result.summaries().isEmpty()) {
      appendSummaryTable(out, result, useColor);
      out.append(System.lineSeparator());
      if (verbose && !result.findings().isEmpty()) {
        appendVerboseFindings(out, result.findings(), useColor);
        out.append(System.lineSeparator());
      }
    } else if (!quiet) {
      out.append("No mapping violations found.")
          .append(System.lineSeparator())
          .append(System.lineSeparator());
    }

    if (!quiet && !result.notices().isEmpty()) {
      appendNotices(out, result.notices(), useColor);
      out.append(System.lineSeparator());
    }

    out.append(formatVerdict(result, useColor)).append(System.lineSeparator());

    if (!reportPaths.isEmpty()) {
      out.append("Reports:").append(System.lineSeparator());
      for (Path path : reportPaths) {
        out.append("  - ").append(path).append(System.lineSeparator());
      }
    }

    return out.toString();
  }

  @Override
  public void write(ScanResult result, Path output) throws IOException {
    Objects.requireNonNull(result, "result");
    Objects.requireNonNull(output, "output");
    Path parent = output.getParent();
    if (parent != null) {
      Files.createDirectories(parent);
    }
    Files.writeString(output, format(result), StandardCharsets.UTF_8);
  }

  /**
   * Prints the formatted console report to {@code System.out}.
   *
   * @param result the scan result to print
   */
  public void print(ScanResult result) {
    print(result, System.out);
  }

  /**
   * Prints the formatted console report to the given stream.
   *
   * @param result the scan result to print
   * @param stream the target print stream
   */
  public void print(ScanResult result, PrintStream stream) {
    Objects.requireNonNull(stream, "stream");
    stream.print(format(result));
    stream.flush();
  }

  boolean shouldUseColor() {
    return switch (ansiMode) {
      case ALWAYS -> true;
      case NEVER -> false;
      case AUTO -> {
        String noColor = envLookup.apply("NO_COLOR");
        yield (noColor == null || noColor.isEmpty()) && ttyDetector.getAsBoolean();
      }
    };
  }

  private void appendSummaryTable(StringBuilder out, ScanResult result, boolean useColor) {
    Map<String, Finding> firstFindingByKey = new LinkedHashMap<>();
    for (Finding finding : result.findings()) {
      String key = summaryKey(finding.ruleId(), finding.entity(), finding.column());
      firstFindingByKey.putIfAbsent(key, finding);
    }

    List<String[]> rows = new ArrayList<>();
    rows.add(new String[] {"RULE", "ENTITY.COLUMN", "BAD ROWS", "EXAMPLE ROW ID"});
    for (ColumnSummary summary : result.summaries()) {
      Finding sample =
          firstFindingByKey.get(summaryKey(summary.ruleId(), summary.entity(), summary.column()));
      String exampleId = sample == null ? "-" : formatRowId(sample.rowId());
      rows.add(
          new String[] {
            summary.ruleId(),
            summary.entity() + "." + summary.column(),
            Long.toString(summary.totalBadRows()),
            exampleId
          });
    }

    int[] widths = new int[4];
    for (String[] row : rows) {
      for (int i = 0; i < 4; i++) {
        widths[i] = Math.max(widths[i], row[i].length());
      }
    }

    String header = formatTableRow(rows.get(0), widths);
    out.append(style(header, ANSI_BOLD, useColor)).append(System.lineSeparator());
    out.append("-".repeat(header.length())).append(System.lineSeparator());
    for (int i = 1; i < rows.size(); i++) {
      out.append(formatTableRow(rows.get(i), widths)).append(System.lineSeparator());
    }
  }

  private void appendVerboseFindings(StringBuilder out, List<Finding> findings, boolean useColor) {
    out.append(style("Sample findings:", ANSI_BOLD, useColor)).append(System.lineSeparator());
    for (Finding finding : findings) {
      String severityLabel =
          finding.severity() == Severity.ERROR
              ? style(finding.severity().name(), ANSI_RED, useColor)
              : style(finding.severity().name(), ANSI_YELLOW, useColor);
      out.append(
              String.format(
                  "  [%s] %s %s.%s rowId=%s observed=%s - %s%n",
                  severityLabel,
                  finding.ruleId(),
                  finding.entity(),
                  finding.column(),
                  formatRowId(finding.rowId()),
                  finding.observedValue() == null ? "null" : finding.observedValue(),
                  finding.message()))
          .append(String.format("         SQL: %s%n", finding.suggestedSql()));
    }
  }

  private void appendNotices(StringBuilder out, List<Notice> notices, boolean useColor) {
    out.append(style("Notices:", ANSI_BOLD, useColor)).append(System.lineSeparator());
    for (Notice notice : notices) {
      String level = style(notice.level(), ANSI_YELLOW, useColor);
      out.append(
          String.format(
              "  [%s] %s (%s): %s%n", level, notice.entity(), notice.code(), notice.message()));
    }
  }

  private String formatVerdict(ScanResult result, boolean useColor) {
    if (result.summaries().isEmpty()) {
      return style("PASS", ANSI_GREEN, useColor) + ": 0 bad rows";
    }
    long totalBadRows = result.summaries().stream().mapToLong(ColumnSummary::totalBadRows).sum();
    boolean hasErrors = result.hasFindingsAtOrAbove(Severity.ERROR);
    String status =
        hasErrors ? style("FAIL", ANSI_RED, useColor) : style("WARN", ANSI_YELLOW, useColor);
    return String.format(
        "%s: %d bad row(s) across %d column check(s)",
        status, totalBadRows, result.summaries().size());
  }

  private static String formatTableRow(String[] cols, int[] widths) {
    return String.format(
        "%-" + widths[0] + "s  %-" + widths[1] + "s  %" + widths[2] + "s  %-" + widths[3] + "s",
        cols[0],
        cols[1],
        cols[2],
        cols[3]);
  }

  private static String summaryKey(String ruleId, String entity, String column) {
    return ruleId + "\0" + entity + "\0" + column;
  }

  private static String formatRowId(Map<String, Object> rowId) {
    if (rowId == null || rowId.isEmpty()) {
      return "-";
    }
    return rowId.entrySet().stream()
        .map(entry -> entry.getKey() + "=" + entry.getValue())
        .collect(Collectors.joining(", "));
  }

  private static String style(String text, String ansiCode, boolean useColor) {
    if (!useColor) {
      return text;
    }
    return ansiCode + text + ANSI_RESET;
  }
}
