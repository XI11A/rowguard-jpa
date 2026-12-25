package io.github.xi11a.rowguard.report;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.xi11a.rowguard.model.ColumnSummary;
import io.github.xi11a.rowguard.model.Finding;
import io.github.xi11a.rowguard.model.Meta;
import io.github.xi11a.rowguard.model.ScanResult;
import io.github.xi11a.rowguard.model.Severity;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HtmlReporterTest {

  private static final Pattern EXTERNAL_LINK_TAG =
      Pattern.compile("<link\\b[^>]*https?://", Pattern.CASE_INSENSITIVE);

  @TempDir Path tempDir;

  @Test
  void injectsSerializedJsonIntoSelfContainedTemplateWithoutExternalRequests() throws IOException {
    ScanResult result =
        new ScanResult(
            new Meta(
                "0.1.0-SNAPSHOT",
                Instant.parse("2026-01-15T10:20:30Z"),
                Instant.parse("2026-01-15T10:20:31Z"),
                1000L,
                "PostgreSQL",
                "16.4",
                "public",
                1,
                2,
                List.of("RG005"),
                false),
            List.of(new ColumnSummary("Employee", "employees", "bio", "RG005", 1L, 1)),
            List.of(
                new Finding(
                    "RG005",
                    Severity.WARNING,
                    "Employee",
                    "public",
                    "employees",
                    "bio",
                    "bio",
                    Map.of("id", 7L),
                    "too long </script><script>alert(1)</script> $1 \\n",
                    "Value exceeds mapped length",
                    "SELECT \"id\" FROM \"public\".\"employees\";",
                    "Increase column length.")),
            List.of());

    Path output = tempDir.resolve("report/index.html");
    HtmlReporter reporter = new HtmlReporter();
    reporter.write(result, output);

    String html = Files.readString(output);
    assertThat(html.toLowerCase()).contains("<!doctype html>");
    assertThat(html)
        .contains("<script id=\"rowguard-data\" type=\"application/json\">")
        .contains("<style")
        .contains("<script type=\"module\"")
        .contains("\"ruleId\" : \"RG005\"")
        .contains("<\\/script>")
        .doesNotContain("</script><script>alert(1)</script>")
        .doesNotContain("<script src=")
        .doesNotContain("fonts.googleapis.com")
        .doesNotContain("fetch(\"http")
        .doesNotContain("fetch('http")
        .doesNotContainPattern(EXTERNAL_LINK_TAG);
  }
}
