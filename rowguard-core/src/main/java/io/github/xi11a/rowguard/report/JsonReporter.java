package io.github.xi11a.rowguard.report;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.github.xi11a.rowguard.model.Meta;
import io.github.xi11a.rowguard.model.ScanResult;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Objects;

/**
 * Serializes {@link ScanResult} instances as formatted JSON using Jackson.
 *
 * <p>All Jackson usage in {@code rowguard-core} is intentionally isolated to this class.
 */
public final class JsonReporter implements Reporter {

  private static final String NORMALIZED_VALUE = "NORMALIZED";

  private final ObjectMapper objectMapper;

  /** Creates a JSON reporter configured for ISO-8601 UTC timestamps and pretty-printed output. */
  public JsonReporter() {
    this.objectMapper =
        JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .enable(SerializationFeature.INDENT_OUTPUT)
            .build();
  }

  @Override
  public String format(ScanResult result) {
    Objects.requireNonNull(result, "result");
    try {
      return objectMapper.writeValueAsString(result) + System.lineSeparator();
    } catch (JsonProcessingException ex) {
      throw new UncheckedIOException("Failed to serialize ScanResult as JSON", ex);
    }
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
   * Returns a copy of the given {@link ScanResult} with volatile metadata fields normalized for
   * deterministic golden-file comparisons.
   *
   * @param result the scan result to normalize
   * @return a scan result with volatile timestamps, durations, and versions normalized
   */
  public static ScanResult normalizeForGolden(ScanResult result) {
    Objects.requireNonNull(result, "result");
    Meta meta = result.meta();
    Meta normalizedMeta =
        new Meta(
            NORMALIZED_VALUE,
            Instant.EPOCH,
            Instant.EPOCH,
            0L,
            meta.databaseProduct(),
            NORMALIZED_VALUE,
            meta.schema(),
            meta.entitiesScanned(),
            meta.columnsScanned(),
            meta.rulesEnabled(),
            meta.valuesRedacted());
    return new ScanResult(normalizedMeta, result.summaries(), result.findings(), result.notices());
  }
}
