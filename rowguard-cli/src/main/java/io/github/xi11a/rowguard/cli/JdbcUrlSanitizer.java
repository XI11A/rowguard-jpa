package io.github.xi11a.rowguard.cli;

import java.util.regex.Pattern;

/**
 * Sanitizes JDBC URLs and error text so passwords and userinfo credentials never appear in console
 * output or logs.
 */
public final class JdbcUrlSanitizer {

  private static final Pattern PASSWORD_PARAM = Pattern.compile("(?i)([?&;]password=)([^&;#\\s]*)");
  private static final Pattern USERINFO = Pattern.compile("(://[^:/@\\s]+:)([^@\\s]+)(@)");

  private JdbcUrlSanitizer() {}

  /**
   * Masks credential query parameters and embedded userinfo passwords in a JDBC URL.
   *
   * @param jdbcUrl input JDBC URL (may be {@code null})
   * @return sanitized URL safe for printing
   */
  public static String sanitizeUrl(String jdbcUrl) {
    if (jdbcUrl == null) {
      return "";
    }
    String masked = PASSWORD_PARAM.matcher(jdbcUrl).replaceAll("$1[REDACTED]");
    return USERINFO.matcher(masked).replaceAll("$1[REDACTED]$3");
  }

  /**
   * Masks JDBC credential patterns and any explicit secret value inside an error message.
   *
   * @param message message text (may be {@code null})
   * @param secret resolved password to scrub if present (may be {@code null})
   * @return sanitized error text
   */
  public static String sanitizeMessage(String message, String secret) {
    if (message == null || message.isBlank()) {
      return "Unexpected error";
    }
    String sanitized = sanitizeUrl(message);
    if (secret != null && !secret.isEmpty()) {
      sanitized = sanitized.replace(secret, "[REDACTED]");
    }
    return sanitized;
  }
}
