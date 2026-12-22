package io.github.xi11a.rowguard.report;

import io.github.xi11a.rowguard.model.ScanResult;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Generates a self-contained HTML report by injecting serialized {@link ScanResult} JSON into the
 * bundled {@code /report/template.html} resource.
 */
public final class HtmlReporter implements Reporter {

  private static final String TEMPLATE_RESOURCE = "/report/template.html";
  private static final String DATA_SCRIPT_START =
      "<script id=\"rowguard-data\" type=\"application/json\">";
  private static final String DATA_SCRIPT_END = "</script>";

  private final JsonReporter jsonReporter;
  private final String template;

  /** Creates an HTML reporter using the bundled {@code /report/template.html} resource. */
  public HtmlReporter() {
    this(new JsonReporter(), loadDefaultTemplate());
  }

  HtmlReporter(JsonReporter jsonReporter, String template) {
    this.jsonReporter = Objects.requireNonNull(jsonReporter, "jsonReporter");
    this.template = Objects.requireNonNull(template, "template");
  }

  @Override
  public String format(ScanResult result) {
    Objects.requireNonNull(result, "result");
    int startIdx = template.indexOf(DATA_SCRIPT_START);
    if (startIdx < 0) {
      throw new IllegalStateException("HTML report template is missing " + DATA_SCRIPT_START);
    }
    int contentStart = startIdx + DATA_SCRIPT_START.length();
    int endIdx = template.indexOf(DATA_SCRIPT_END, contentStart);
    if (endIdx < 0) {
      throw new IllegalStateException(
          "HTML report template is missing closing " + DATA_SCRIPT_END + " for rowguard-data");
    }

    String rawJson = jsonReporter.format(result).stripTrailing();
    String safeJson = escapeForInlineHtmlScript(rawJson);
    return template.substring(0, contentStart)
        + System.lineSeparator()
        + safeJson
        + System.lineSeparator()
        + template.substring(endIdx);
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

  static String escapeForInlineHtmlScript(String json) {
    return json.replace("</", "<\\/").replace("<!--", "<\\!--");
  }

  private static String loadDefaultTemplate() {
    try (InputStream stream = HtmlReporter.class.getResourceAsStream(TEMPLATE_RESOURCE)) {
      if (stream == null) {
        throw new IllegalStateException(
            "Bundled HTML report template not found on classpath: " + TEMPLATE_RESOURCE);
      }
      return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException ex) {
      throw new UncheckedIOException("Failed to read bundled HTML report template", ex);
    }
  }
}
