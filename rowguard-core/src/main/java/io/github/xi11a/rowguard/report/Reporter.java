package io.github.xi11a.rowguard.report;

import io.github.xi11a.rowguard.model.ScanResult;
import java.io.IOException;
import java.nio.file.Path;

/** Formats and writes a {@link ScanResult} to an output representation or file. */
public interface Reporter {

  /**
   * Formats the scan result as a string.
   *
   * @param result the scan result to format
   * @return the formatted representation
   */
  String format(ScanResult result);

  /**
   * Formats and writes the scan result to the given path.
   *
   * @param result the scan result to write
   * @param output the destination file path
   * @throws IOException if creating parent directories or writing the file fails
   */
  void write(ScanResult result, Path output) throws IOException;
}
