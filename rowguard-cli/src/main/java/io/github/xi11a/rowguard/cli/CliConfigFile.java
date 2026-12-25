package io.github.xi11a.rowguard.cli;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/**
 * Loads {@code .properties} configuration files for {@code rowguard scan --config <path>} so
 * non-secret defaults can live in version control while explicit CLI flags override them.
 */
final class CliConfigFile {

  private final Map<String, String> values;
  private final Map<String, String> hibernateProperties;

  private CliConfigFile(Map<String, String> values, Map<String, String> hibernateProperties) {
    this.values = values;
    this.hibernateProperties = hibernateProperties;
  }

  static CliConfigFile load(Path path) {
    if (path == null) {
      return new CliConfigFile(Map.of(), Map.of());
    }
    if (!Files.exists(path) || !Files.isRegularFile(path)) {
      throw new IllegalArgumentException("Config file does not exist: " + path);
    }
    Properties props = new Properties();
    try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
      props.load(reader);
    } catch (IOException ex) {
      throw new IllegalArgumentException(
          "Failed to read config file " + path + ": " + ex.getMessage(), ex);
    }

    Map<String, String> normalized = new LinkedHashMap<>();
    Map<String, String> hibernate = new LinkedHashMap<>();
    for (String key : props.stringPropertyNames()) {
      String rawVal = props.getProperty(key);
      if (rawVal == null) {
        continue;
      }
      String trimmedKey = key.trim();
      if (trimmedKey.startsWith("hibernate.")) {
        hibernate.put(trimmedKey.substring("hibernate.".length()), rawVal.trim());
        continue;
      }
      String canonical = canonicalKey(trimmedKey);
      if (canonical == null) {
        throw new IllegalArgumentException(
            "Unknown configuration key '" + trimmedKey + "' in " + path + ".");
      }
      normalized.put(canonical, rawVal.trim());
    }
    return new CliConfigFile(normalized, hibernate);
  }

  String stringValue(String key) {
    String value = values.get(key);
    return value == null || value.isBlank() ? null : value;
  }

  boolean booleanValue(String key, boolean current) {
    String value = stringValue(key);
    if (value == null) {
      return current;
    }
    if ("true".equalsIgnoreCase(value)) {
      return true;
    }
    if ("false".equalsIgnoreCase(value)) {
      return false;
    }
    throw new IllegalArgumentException(
        "Invalid boolean value '" + value + "' for config key '" + key + "'.");
  }

  int intValue(String key, int current) {
    String value = stringValue(key);
    if (value == null) {
      return current;
    }
    try {
      return Integer.parseInt(value);
    } catch (NumberFormatException ex) {
      throw new IllegalArgumentException(
          "Invalid integer value '" + value + "' for config key '" + key + "'.", ex);
    }
  }

  List<String> listValue(String key) {
    String value = stringValue(key);
    if (value == null) {
      return List.of();
    }
    return Arrays.stream(value.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
  }

  List<Path> pathListValue(String key) {
    return listValue(key).stream().map(Path::of).toList();
  }

  Map<String, String> hibernateProperties() {
    return hibernateProperties;
  }

  private static String canonicalKey(String rawKey) {
    String compact = rawKey.toLowerCase(Locale.ROOT).replace("-", "").replace("_", "");
    return switch (compact) {
      case "classes" -> "classes";
      case "classpath" -> "classpath";
      case "jdbcurl" -> "jdbcUrl";
      case "user" -> "user";
      case "passwordenv" -> "passwordEnv";
      case "passwordfile" -> "passwordFile";
      case "schema" -> "schema";
      case "namingstrategy" -> "namingStrategy";
      case "rules" -> "rules";
      case "includeoptin" -> "includeOptIn";
      case "excludeentity", "excludeentities" -> "excludeEntities";
      case "excludetable", "excludetables" -> "excludeTables";
      case "excludecolumn", "excludecolumns" -> "excludeColumns";
      case "maxfindingsperrule" -> "maxFindingsPerRule";
      case "statementtimeout", "statementtimeoutseconds" -> "statementTimeout";
      case "assumedefaultlength" -> "assumeDefaultLength";
      case "redactvalues" -> "redactValues";
      case "changedsince" -> "changedSince";
      case "watermarkcolumn", "watermarkcolumns" -> "watermarkColumns";
      case "report", "htmlreport" -> "report";
      case "json", "jsonreport" -> "json";
      case "failon" -> "failOn";
      case "quiet" -> "quiet";
      case "verbose" -> "verbose";
      default -> null;
    };
  }
}
