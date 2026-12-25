package io.github.xi11a.rowguard.sql;

import java.util.Locale;
import java.util.Set;

/**
 * Enforces read-only SQL construction by validating that every executed query is a single {@code
 * SELECT} statement.
 */
public final class SqlGuard {

  private static final Set<String> FORBIDDEN_TOKENS =
      Set.of(
          "INSERT",
          "UPDATE",
          "DELETE",
          "MERGE",
          "DROP",
          "ALTER",
          "TRUNCATE",
          "CREATE",
          "GRANT",
          "REVOKE",
          "COMMIT",
          "COPY",
          "CALL",
          "DO",
          "LOCK");

  private SqlGuard() {}

  /**
   * Validates that {@code sql} is a single read-only {@code SELECT} statement with no chained
   * statements or write/DDL/locking clauses.
   *
   * @param sql SQL query string to validate
   * @return the original {@code sql} string if valid
   * @throws IllegalStateException if the SQL is blank, does not start with {@code SELECT}, contains
   *     chained statements, or contains forbidden write/DDL keywords
   */
  public static String check(String sql) {
    if (sql == null || sql.isBlank()) {
      throw new IllegalStateException("SQL statement must not be blank");
    }

    int len = sql.length();
    int i = skipWhitespaceAndComments(sql, 0);
    if (i >= len) {
      throw new IllegalStateException("SQL statement contains only whitespace or comments");
    }

    // Read the very first SQL keyword.
    int wordStart = i;
    while (i < len && Character.isLetterOrDigit(sql.charAt(i))) {
      i++;
    }
    String firstKeyword = sql.substring(wordStart, i).toUpperCase(Locale.ROOT);
    if (!"SELECT".equals(firstKeyword)) {
      throw new IllegalStateException(
          "Only SELECT statements are allowed by SqlGuard, got: " + firstKeyword);
    }
    if (i < len) {
      char next = sql.charAt(i);
      if (!Character.isWhitespace(next) && next != '(' && next != '*') {
        throw new IllegalStateException(
            "Only SELECT statements are allowed by SqlGuard, got unexpected token after SELECT");
      }
    }

    // Scan remaining SQL outside quotes/comments for semicolons or forbidden top-level tokens.
    boolean sawTerminatingSemicolon = false;
    while (i < len) {
      i = skipWhitespaceAndComments(sql, i);
      if (i >= len) {
        break;
      }
      if (sawTerminatingSemicolon) {
        throw new IllegalStateException("Chained SQL statements are not allowed by SqlGuard");
      }
      char c = sql.charAt(i);
      if (c == '\'') {
        i = skipSingleQuoted(sql, i);
      } else if (c == '"') {
        i = skipDoubleQuoted(sql, i);
      } else if (c == '`') {
        i = skipBacktickQuoted(sql, i);
      } else if (c == ';') {
        sawTerminatingSemicolon = true;
        i++;
      } else if (Character.isLetter(c) || c == '_') {
        int start = i;
        while (i < len && (Character.isLetterOrDigit(sql.charAt(i)) || sql.charAt(i) == '_')) {
          i++;
        }
        String token = sql.substring(start, i).toUpperCase(Locale.ROOT);
        if (FORBIDDEN_TOKENS.contains(token) || "INTO".equals(token)) {
          throw new IllegalStateException("Forbidden SQL keyword detected by SqlGuard: " + token);
        }
      } else {
        i++;
      }
    }

    return sql;
  }

  private static int skipWhitespaceAndComments(String sql, int pos) {
    int len = sql.length();
    int i = pos;
    while (i < len) {
      char c = sql.charAt(i);
      if (Character.isWhitespace(c)) {
        i++;
      } else if (c == '-' && i + 1 < len && sql.charAt(i + 1) == '-') {
        i += 2;
        while (i < len && sql.charAt(i) != '\n') {
          i++;
        }
      } else if (c == '/' && i + 1 < len && sql.charAt(i + 1) == '*') {
        i += 2;
        int depth = 1;
        while (i < len && depth > 0) {
          if (sql.charAt(i) == '/' && i + 1 < len && sql.charAt(i + 1) == '*') {
            depth++;
            i += 2;
          } else if (sql.charAt(i) == '*' && i + 1 < len && sql.charAt(i + 1) == '/') {
            depth--;
            i += 2;
          } else {
            i++;
          }
        }
        if (depth > 0) {
          throw new IllegalStateException("Unterminated SQL block comment");
        }
      } else {
        break;
      }
    }
    return i;
  }

  private static int skipSingleQuoted(String sql, int pos) {
    int len = sql.length();
    int i = pos + 1;
    while (i < len) {
      if (sql.charAt(i) == '\'') {
        if (i + 1 < len && sql.charAt(i + 1) == '\'') {
          i += 2;
        } else {
          return i + 1;
        }
      } else {
        i++;
      }
    }
    throw new IllegalStateException("Unterminated SQL string literal");
  }

  private static int skipDoubleQuoted(String sql, int pos) {
    int len = sql.length();
    int i = pos + 1;
    while (i < len) {
      if (sql.charAt(i) == '"') {
        if (i + 1 < len && sql.charAt(i + 1) == '"') {
          i += 2;
        } else {
          return i + 1;
        }
      } else {
        i++;
      }
    }
    throw new IllegalStateException("Unterminated SQL quoted identifier");
  }

  private static int skipBacktickQuoted(String sql, int pos) {
    int len = sql.length();
    int i = pos + 1;
    while (i < len) {
      if (sql.charAt(i) == '`') {
        if (i + 1 < len && sql.charAt(i + 1) == '`') {
          i += 2;
        } else {
          return i + 1;
        }
      } else {
        i++;
      }
    }
    throw new IllegalStateException("Unterminated SQL backtick-quoted identifier");
  }
}
