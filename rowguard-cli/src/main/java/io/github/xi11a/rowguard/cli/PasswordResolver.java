package io.github.xi11a.rowguard.cli;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.function.Function;

/**
 * Resolves the database password from {@code --password-env}, {@code --password-file}, or {@code
 * --password}, enforcing single-source configuration and warning on inline CLI secrets.
 */
public final class PasswordResolver {

  private PasswordResolver() {}

  /**
   * Resolves a database password from exactly one configured source.
   *
   * @param passwordEnv environment variable name, or {@code null}
   * @param passwordFile path to file containing the password, or {@code null}
   * @param inlinePassword literal password value, or {@code null}
   * @param envLookup environment lookup function
   * @param err writer for security warnings
   * @return resolved password string
   * @throws IllegalArgumentException if zero or multiple sources are given, or the chosen source is
   *     missing/empty/unreadable
   */
  public static String resolve(
      String passwordEnv,
      Path passwordFile,
      String inlinePassword,
      Function<String, String> envLookup,
      PrintWriter err) {
    Objects.requireNonNull(envLookup, "envLookup must not be null");
    Objects.requireNonNull(err, "err must not be null");

    int sources = 0;
    if (passwordEnv != null && !passwordEnv.isBlank()) {
      sources++;
    }
    if (passwordFile != null) {
      sources++;
    }
    if (inlinePassword != null) {
      sources++;
    }

    if (sources == 0) {
      throw new IllegalArgumentException(
          "Missing database password. Provide --password-env <VAR>, --password-file <path>, or --password <value>.");
    }
    if (sources > 1) {
      throw new IllegalArgumentException(
          "Specify only one of --password-env, --password-file, or --password.");
    }

    if (passwordEnv != null && !passwordEnv.isBlank()) {
      String value = envLookup.apply(passwordEnv);
      if (value == null || value.isEmpty()) {
        throw new IllegalArgumentException(
            "Environment variable '" + passwordEnv + "' for --password-env is not set or empty.");
      }
      return value;
    }

    if (passwordFile != null) {
      if (!Files.isRegularFile(passwordFile) || !Files.isReadable(passwordFile)) {
        throw new IllegalArgumentException(
            "Password file does not exist or is not readable: " + passwordFile);
      }
      try {
        String content = Files.readString(passwordFile, StandardCharsets.UTF_8);
        String trimmed = stripTrailingLineEndings(content);
        if (trimmed.isEmpty()) {
          throw new IllegalArgumentException("Password file is empty: " + passwordFile);
        }
        return trimmed;
      } catch (IOException e) {
        throw new IllegalArgumentException(
            "Failed to read password file '" + passwordFile + "': " + e.getMessage(), e);
      }
    }

    err.println(
        "WARNING: Passing --password on the command line can expose secrets in shell history and process listings. Prefer --password-env or --password-file.");
    err.flush();
    if (inlinePassword.isEmpty()) {
      throw new IllegalArgumentException("--password must not be empty.");
    }
    return inlinePassword;
  }

  private static String stripTrailingLineEndings(String text) {
    int end = text.length();
    while (end > 0) {
      char ch = text.charAt(end - 1);
      if (ch == '\n' || ch == '\r') {
        end--;
      } else {
        break;
      }
    }
    return text.substring(0, end);
  }
}
