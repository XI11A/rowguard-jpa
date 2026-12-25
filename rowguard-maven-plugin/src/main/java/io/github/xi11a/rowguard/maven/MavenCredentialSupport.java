package io.github.xi11a.rowguard.maven;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * Resolves database passwords and redacts JDBC credentials from Maven plugin error messages and
 * logs.
 */
final class MavenCredentialSupport {

  private static final Pattern PASSWORD_PARAM = Pattern.compile("(?i)([?&;]password=)([^&;#\\s]*)");
  private static final Pattern USERINFO = Pattern.compile("(://[^:/@\\s]+:)([^@\\s]+)(@)");

  private MavenCredentialSupport() {}

  static String resolvePassword(
      String passwordEnv,
      Path passwordFile,
      String inlinePassword,
      Function<String, String> envLookup,
      Consumer<String> warnLogger) {
    Objects.requireNonNull(envLookup, "envLookup must not be null");
    Objects.requireNonNull(warnLogger, "warnLogger must not be null");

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
          "Missing database password. Set passwordEnv, passwordFile, or password.");
    }
    if (sources > 1) {
      throw new IllegalArgumentException(
          "Specify only one of passwordEnv, passwordFile, or password.");
    }

    if (passwordEnv != null && !passwordEnv.isBlank()) {
      String value = envLookup.apply(passwordEnv.trim());
      if (value == null || value.isEmpty()) {
        throw new IllegalArgumentException(
            "Environment variable '" + passwordEnv + "' for passwordEnv is not set or empty.");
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

    warnLogger.accept(
        "Passing <password> directly in Maven configuration can expose secrets in build files or CLI logs. Prefer passwordEnv or passwordFile.");
    if (inlinePassword.isEmpty()) {
      throw new IllegalArgumentException("password must not be empty.");
    }
    return inlinePassword;
  }

  static String sanitizeUrl(String jdbcUrl) {
    if (jdbcUrl == null) {
      return "";
    }
    String masked = PASSWORD_PARAM.matcher(jdbcUrl).replaceAll("$1[REDACTED]");
    return USERINFO.matcher(masked).replaceAll("$1[REDACTED]$3");
  }

  static String sanitizeMessage(String message, String secret) {
    if (message == null || message.isBlank()) {
      return "Unexpected error";
    }
    String sanitized = sanitizeUrl(message);
    if (secret != null && !secret.isEmpty()) {
      sanitized = sanitized.replace(secret, "[REDACTED]");
    }
    return sanitized;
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
