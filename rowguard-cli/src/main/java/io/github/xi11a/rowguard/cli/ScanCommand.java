package io.github.xi11a.rowguard.cli;

import com.mysql.cj.jdbc.MysqlDataSource;
import io.github.xi11a.rowguard.RowGuard;
import io.github.xi11a.rowguard.cli.RowGuardCli.RuntimeFailureException;
import io.github.xi11a.rowguard.dialect.DbDialect;
import io.github.xi11a.rowguard.dialect.DialectRegistry;
import io.github.xi11a.rowguard.mapping.NamingStrategyOption;
import io.github.xi11a.rowguard.model.ScanResult;
import io.github.xi11a.rowguard.model.Severity;
import io.github.xi11a.rowguard.report.ConsoleReporter;
import io.github.xi11a.rowguard.report.ConsoleReporter.AnsiMode;
import io.github.xi11a.rowguard.report.HtmlReporter;
import io.github.xi11a.rowguard.report.JsonReporter;
import io.github.xi11a.rowguard.rule.Rule;
import io.github.xi11a.rowguard.rule.Rules;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.function.Function;
import javax.sql.DataSource;
import org.mariadb.jdbc.MariaDbDataSource;
import org.postgresql.ds.PGSimpleDataSource;
import picocli.CommandLine.Command;
import picocli.CommandLine.ExitCode;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.ParameterException;
import picocli.CommandLine.Spec;

/**
 * Scans a PostgreSQL, MySQL, or MariaDB database against compiled JPA/Hibernate entity classes and
 * emits console, JSON, and/or HTML reports.
 */
@Command(
    name = "scan",
    mixinStandardHelpOptions = true,
    description = "Scan database rows against JPA/Hibernate entity mappings.")
public final class ScanCommand implements Callable<Integer> {

  enum FailOn {
    ERROR,
    WARNING,
    NONE;

    static FailOn parse(String raw) {
      if (raw == null || raw.isBlank()) {
        return ERROR;
      }
      return switch (raw.trim().toLowerCase(Locale.ROOT)) {
        case "error" -> ERROR;
        case "warning" -> WARNING;
        case "none" -> NONE;
        default ->
            throw new IllegalArgumentException(
                "Invalid --fail-on value '" + raw + "'. Expected error, warning, or none.");
      };
    }
  }

  @Spec private CommandSpec spec;

  private final Function<String, String> envLookup;

  @Option(
      names = "--config",
      paramLabel = "<path>",
      description =
          "Load reusable scan options from a .properties file (explicit CLI flags override).")
  private Path configPath;

  @Option(
      names = "--classes",
      arity = "1..*",
      paramLabel = "<path>",
      description = "Directories or JARs with compiled entity classes (repeatable).")
  private List<Path> classes = new ArrayList<>();

  @Option(
      names = "--classpath",
      arity = "1..*",
      paramLabel = "<path>",
      description = "Extra JARs/directories needed to load entity classes (repeatable).")
  private List<Path> classpath = new ArrayList<>();

  @Option(
      names = "--jdbc-url",
      paramLabel = "<url>",
      description =
          "Database JDBC URL (jdbc:postgresql://..., jdbc:mysql://..., or jdbc:mariadb://...).")
  private String jdbcUrl;

  @Option(
      names = "--user",
      paramLabel = "<name>",
      description = "Database username (read-only role recommended).")
  private String user;

  @Option(
      names = "--password-env",
      paramLabel = "<VAR>",
      description = "Read database password from environment variable.")
  private String passwordEnv;

  @Option(
      names = "--password-file",
      paramLabel = "<path>",
      description = "Read database password from a file.")
  private Path passwordFile;

  @Option(
      names = "--password",
      paramLabel = "<value>",
      description = "Database password (discouraged; prefer --password-env or --password-file).")
  private String password;

  @Option(
      names = "--schema",
      paramLabel = "<name>",
      description =
          "Default schema or catalog when an entity omits @Table(schema) (auto-detected per dialect when omitted).")
  private String schema;

  @Option(
      names = "--naming-strategy",
      defaultValue = "spring",
      paramLabel = "<spring|jpa|fqcn>",
      description = "Physical naming strategy: spring, jpa, or FQCN. Default: ${DEFAULT-VALUE}.")
  private String namingStrategy = "spring";

  @Option(
      names = "--hibernate-property",
      paramLabel = "<k=v>",
      description = "Additional Hibernate bootstrap property (repeatable).")
  private List<String> hibernateProperties = new ArrayList<>();

  @Option(
      names = "--rules",
      defaultValue = "default",
      paramLabel = "<default|all|RG001,...>",
      description =
          "Comma-separated rule IDs, 'default' (excluding opt-in rules), or 'all'. Default: ${DEFAULT-VALUE}.")
  private String rulesOption = "default";

  @Option(
      names = "--include-opt-in",
      description = "Include opt-in rules such as RG010 alongside default or selected rules.")
  private boolean includeOptIn;

  @Option(
      names = "--exclude-entity",
      paramLabel = "<glob>",
      description = "Glob pattern excluding matching entity names (repeatable).")
  private List<String> excludeEntities = new ArrayList<>();

  @Option(
      names = "--exclude-table",
      paramLabel = "<glob>",
      description = "Glob pattern excluding matching table names (repeatable).")
  private List<String> excludeTables = new ArrayList<>();

  @Option(
      names = "--exclude-column",
      paramLabel = "<glob>",
      description =
          "Glob pattern excluding matching columns (column, Entity.column, table.column, or Entity.attr) (repeatable).")
  private List<String> excludeColumns = new ArrayList<>();

  @Option(
      names = "--max-findings-per-rule",
      defaultValue = "100",
      paramLabel = "<n>",
      description = "Maximum sampled rows per rule per column. Default: ${DEFAULT-VALUE}.")
  private int maxFindingsPerRule = 100;

  @Option(
      names = "--statement-timeout",
      defaultValue = "30",
      paramLabel = "<seconds>",
      description = "PostgreSQL statement timeout in seconds. Default: ${DEFAULT-VALUE}.")
  private int statementTimeoutSeconds = 30;

  @Option(
      names = "--assume-default-length",
      description = "Check String fields without explicit @Column(length) against 255.")
  private boolean assumeDefaultLength;

  @Option(
      names = "--redact-values",
      description = "Replace observed database values with «redacted» while keeping row IDs.")
  private boolean redactValues;

  @Option(
      names = "--changed-since",
      paramLabel = "<iso-instant>",
      description =
          "Only scan rows whose watermark column is >= this ISO-8601 UTC timestamp (for example 2026-12-01T00:00:00Z).")
  private String changedSinceRaw;

  @Option(
      names = "--watermark-column",
      paramLabel = "<col|table=col>",
      description =
          "Timestamp watermark column for --changed-since, or table=column override (repeatable).")
  private List<String> watermarkColumns = new ArrayList<>();

  @Option(
      names = "--report",
      paramLabel = "<path>",
      description = "Write the self-contained HTML report to <path>.")
  private Path htmlReportPath;

  @Option(names = "--json", paramLabel = "<path>", description = "Write the JSON report to <path>.")
  private Path jsonReportPath;

  @Option(
      names = "--fail-on",
      defaultValue = "error",
      paramLabel = "<error|warning|none>",
      description =
          "Exit with code 1 when findings reach this severity. Default: ${DEFAULT-VALUE}.")
  private String failOn = "error";

  @Option(names = "--quiet", description = "Suppress scan header, notices, and clean-scan prose.")
  private boolean quiet;

  @Option(names = "--verbose", description = "Print full metadata and sample SQL findings.")
  private boolean verbose;

  /** Creates the {@code scan} subcommand using {@link System#getenv(String)}. */
  public ScanCommand() {
    this(System::getenv);
  }

  ScanCommand(Function<String, String> envLookup) {
    this.envLookup = Objects.requireNonNull(envLookup, "envLookup must not be null");
  }

  @Override
  public Integer call() {
    PrintWriter out = spec.commandLine().getOut();
    PrintWriter err = spec.commandLine().getErr();

    FailOn failOnThreshold;
    List<Rule> enabledRules;
    NamingStrategyOption namingOption;
    Map<String, String> parsedHibernateProps;
    Instant changedSinceInstant = null;
    WatermarkSpec watermarkSpec;
    String resolvedPassword;
    DbDialect dialect;

    try {
      CliConfigFile configFile = CliConfigFile.load(configPath);
      applyConfigFile(configFile, spec.commandLine().getParseResult());
      if (classes == null || classes.isEmpty()) {
        throw new IllegalArgumentException(
            "Missing required option '--classes' (supply on CLI or via --config).");
      }
      if (quiet && verbose) {
        throw new IllegalArgumentException("--quiet and --verbose cannot be used together.");
      }
      try {
        dialect = DialectRegistry.forJdbcUrl(jdbcUrl);
      } catch (IllegalArgumentException | UnsupportedOperationException ex) {
        throw new IllegalArgumentException(
            "--jdbc-url must use a supported dialect (jdbc:postgresql:, jdbc:mysql:, or jdbc:mariadb:): "
                + ex.getMessage(),
            ex);
      }
      if (user == null || user.isBlank()) {
        throw new IllegalArgumentException("--user must not be blank.");
      }
      if (maxFindingsPerRule <= 0) {
        throw new IllegalArgumentException("--max-findings-per-rule must be positive.");
      }
      if (statementTimeoutSeconds <= 0) {
        throw new IllegalArgumentException("--statement-timeout must be positive.");
      }
      if (changedSinceRaw != null) {
        if (changedSinceRaw.isBlank()) {
          throw new IllegalArgumentException("--changed-since must not be blank.");
        }
        try {
          changedSinceInstant = Instant.parse(changedSinceRaw.trim());
        } catch (DateTimeParseException ex) {
          throw new IllegalArgumentException(
              "Invalid --changed-since timestamp '"
                  + changedSinceRaw
                  + "'. Expected ISO-8601 UTC instant (e.g. 2026-12-01T00:00:00Z).",
              ex);
        }
      }
      watermarkSpec = parseWatermarkColumns(watermarkColumns);
      if (changedSinceInstant != null
          && watermarkSpec.defaultColumn() == null
          && watermarkSpec.tableOverrides().isEmpty()) {
        throw new IllegalArgumentException(
            "--watermark-column is required when --changed-since is specified.");
      }
      failOnThreshold = FailOn.parse(failOn);
      enabledRules = parseRules(rulesOption);
      namingOption = NamingStrategyOption.parse(namingStrategy);
      Map<String, String> mergedHibernateProps =
          new LinkedHashMap<>(configFile.hibernateProperties());
      mergedHibernateProps.putAll(parseHibernateProperties(hibernateProperties));
      parsedHibernateProps = mergedHibernateProps;
      resolvedPassword =
          PasswordResolver.resolve(passwordEnv, passwordFile, password, envLookup, err);
    } catch (IllegalArgumentException ex) {
      throw new ParameterException(spec.commandLine(), ex.getMessage(), ex);
    }

    ScanResult result;
    try {
      DataSource dataSource = createDataSource(dialect, jdbcUrl, user, resolvedPassword);

      RowGuard.Builder builder =
          RowGuard.builder()
              .scanPaths(classes)
              .extraClasspath(classpath)
              .dataSource(dataSource)
              .dialect(dialect)
              .schema(schema)
              .namingStrategy(namingOption)
              .rules(enabledRules)
              .includeOptInRules(includeOptIn)
              .maxFindingsPerRule(maxFindingsPerRule)
              .statementTimeoutSeconds(statementTimeoutSeconds)
              .assumeDefaultLength(assumeDefaultLength)
              .redactValues(redactValues);

      if (changedSinceInstant != null) {
        builder.changedSince(changedSinceInstant);
        if (watermarkSpec.defaultColumn() != null) {
          builder.watermarkColumn(watermarkSpec.defaultColumn());
        }
        for (Map.Entry<String, String> entry : watermarkSpec.tableOverrides().entrySet()) {
          builder.watermarkColumn(entry.getKey(), entry.getValue());
        }
      }

      for (Map.Entry<String, String> entry : parsedHibernateProps.entrySet()) {
        builder.hibernateProperty(entry.getKey(), entry.getValue());
      }
      for (String glob : excludeEntities) {
        builder.excludeEntity(glob);
      }
      for (String glob : excludeTables) {
        builder.excludeTable(glob);
      }
      for (String glob : excludeColumns) {
        builder.excludeColumn(glob);
      }

      result = builder.build().scan();
    } catch (SQLException | RuntimeException | LinkageError ex) {
      throw new RuntimeFailureException(
          JdbcUrlSanitizer.sanitizeMessage(
              "Scan failed for " + JdbcUrlSanitizer.sanitizeUrl(jdbcUrl) + ": " + ex.getMessage(),
              resolvedPassword),
          ex);
    }

    List<Path> writtenReports = new ArrayList<>();
    try {
      if (jsonReportPath != null) {
        new JsonReporter().write(result, jsonReportPath);
        writtenReports.add(jsonReportPath);
      }
      if (htmlReportPath != null) {
        new HtmlReporter().write(result, htmlReportPath);
        writtenReports.add(htmlReportPath);
      }
    } catch (IOException ex) {
      throw new RuntimeFailureException(
          JdbcUrlSanitizer.sanitizeMessage(
              "Failed to write report file: " + ex.getMessage(), resolvedPassword),
          ex);
    }

    ConsoleReporter console = new ConsoleReporter(AnsiMode.AUTO, quiet, verbose, writtenReports);
    out.print(console.format(result));
    out.flush();

    boolean shouldFail =
        switch (failOnThreshold) {
          case ERROR -> result.hasFindingsAtOrAbove(Severity.ERROR);
          case WARNING -> result.hasFindingsAtOrAbove(Severity.WARNING);
          case NONE -> false;
        };
    return shouldFail ? ExitCode.SOFTWARE : ExitCode.OK;
  }

  private static List<Rule> parseRules(String raw) {
    if (raw == null || raw.isBlank() || "default".equalsIgnoreCase(raw.trim())) {
      return Rules.defaults();
    }
    if ("all".equalsIgnoreCase(raw.trim())) {
      return Rules.all();
    }
    List<String> ids =
        Arrays.stream(raw.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    if (ids.isEmpty()) {
      throw new IllegalArgumentException(
          "--rules must list at least one rule ID, 'default', or 'all'.");
    }
    return Rules.byIds(ids);
  }

  private static Map<String, String> parseHibernateProperties(List<String> rawEntries) {
    Map<String, String> props = new LinkedHashMap<>();
    if (rawEntries == null) {
      return props;
    }
    for (String entry : rawEntries) {
      int eq = entry == null ? -1 : entry.indexOf('=');
      if (eq <= 0) {
        throw new IllegalArgumentException(
            "Invalid --hibernate-property '" + entry + "'. Expected key=value format.");
      }
      String key = entry.substring(0, eq).trim();
      String value = entry.substring(eq + 1);
      if (key.isEmpty()) {
        throw new IllegalArgumentException(
            "Invalid --hibernate-property '" + entry + "'. Property key must not be empty.");
      }
      props.put(key, value);
    }
    return props;
  }

  private static WatermarkSpec parseWatermarkColumns(List<String> rawEntries) {
    String defaultCol = null;
    Map<String, String> overrides = new LinkedHashMap<>();
    if (rawEntries == null) {
      return new WatermarkSpec(null, overrides);
    }
    for (String entry : rawEntries) {
      if (entry == null || entry.isBlank()) {
        throw new IllegalArgumentException("--watermark-column must not be blank.");
      }
      int eq = entry.indexOf('=');
      if (eq < 0) {
        defaultCol = entry.trim();
      } else {
        String key = entry.substring(0, eq).trim();
        String col = entry.substring(eq + 1).trim();
        if (key.isEmpty() || col.isEmpty()) {
          throw new IllegalArgumentException(
              "Invalid --watermark-column '" + entry + "'. Expected <column> or <table>=<column>.");
        }
        overrides.put(key, col);
      }
    }
    return new WatermarkSpec(defaultCol, overrides);
  }

  private void applyConfigFile(CliConfigFile config, picocli.CommandLine.ParseResult parseResult) {
    if (!parseResult.hasMatchedOption("--classes")) {
      List<Path> cfgClasses = config.pathListValue("classes");
      if (!cfgClasses.isEmpty()) {
        this.classes = new ArrayList<>(cfgClasses);
      }
    }
    if (!parseResult.hasMatchedOption("--classpath")) {
      List<Path> cfgClasspath = config.pathListValue("classpath");
      if (!cfgClasspath.isEmpty()) {
        this.classpath = new ArrayList<>(cfgClasspath);
      }
    }
    if (!parseResult.hasMatchedOption("--jdbc-url") && config.stringValue("jdbcUrl") != null) {
      this.jdbcUrl = config.stringValue("jdbcUrl");
    }
    if (!parseResult.hasMatchedOption("--user") && config.stringValue("user") != null) {
      this.user = config.stringValue("user");
    }
    if (!parseResult.hasMatchedOption("--password-env")
        && config.stringValue("passwordEnv") != null) {
      this.passwordEnv = config.stringValue("passwordEnv");
    }
    if (!parseResult.hasMatchedOption("--password-file")
        && config.stringValue("passwordFile") != null) {
      this.passwordFile = Path.of(config.stringValue("passwordFile"));
    }
    if (!parseResult.hasMatchedOption("--schema") && config.stringValue("schema") != null) {
      this.schema = config.stringValue("schema");
    }
    if (!parseResult.hasMatchedOption("--naming-strategy")
        && config.stringValue("namingStrategy") != null) {
      this.namingStrategy = config.stringValue("namingStrategy");
    }
    if (!parseResult.hasMatchedOption("--rules") && config.stringValue("rules") != null) {
      this.rulesOption = config.stringValue("rules");
    }
    if (!parseResult.hasMatchedOption("--include-opt-in")) {
      this.includeOptIn = config.booleanValue("includeOptIn", this.includeOptIn);
    }
    List<String> mergedEntities = new ArrayList<>(config.listValue("excludeEntities"));
    if (this.excludeEntities != null) {
      mergedEntities.addAll(this.excludeEntities);
    }
    this.excludeEntities = mergedEntities;

    List<String> mergedTables = new ArrayList<>(config.listValue("excludeTables"));
    if (this.excludeTables != null) {
      mergedTables.addAll(this.excludeTables);
    }
    this.excludeTables = mergedTables;

    List<String> mergedColumns = new ArrayList<>(config.listValue("excludeColumns"));
    if (this.excludeColumns != null) {
      mergedColumns.addAll(this.excludeColumns);
    }
    this.excludeColumns = mergedColumns;

    if (!parseResult.hasMatchedOption("--max-findings-per-rule")) {
      this.maxFindingsPerRule = config.intValue("maxFindingsPerRule", this.maxFindingsPerRule);
    }
    if (!parseResult.hasMatchedOption("--statement-timeout")) {
      this.statementTimeoutSeconds =
          config.intValue("statementTimeout", this.statementTimeoutSeconds);
    }
    if (!parseResult.hasMatchedOption("--assume-default-length")) {
      this.assumeDefaultLength =
          config.booleanValue("assumeDefaultLength", this.assumeDefaultLength);
    }
    if (!parseResult.hasMatchedOption("--redact-values")) {
      this.redactValues = config.booleanValue("redactValues", this.redactValues);
    }
    if (!parseResult.hasMatchedOption("--changed-since")
        && config.stringValue("changedSince") != null) {
      this.changedSinceRaw = config.stringValue("changedSince");
    }
    if (!parseResult.hasMatchedOption("--watermark-column")) {
      List<String> cfgWatermarks = config.listValue("watermarkColumns");
      if (!cfgWatermarks.isEmpty()) {
        this.watermarkColumns = new ArrayList<>(cfgWatermarks);
      }
    }
    if (!parseResult.hasMatchedOption("--report") && config.stringValue("report") != null) {
      this.htmlReportPath = Path.of(config.stringValue("report"));
    }
    if (!parseResult.hasMatchedOption("--json") && config.stringValue("json") != null) {
      this.jsonReportPath = Path.of(config.stringValue("json"));
    }
    if (!parseResult.hasMatchedOption("--fail-on") && config.stringValue("failOn") != null) {
      this.failOn = config.stringValue("failOn");
    }
    if (!parseResult.hasMatchedOption("--quiet")) {
      this.quiet = config.booleanValue("quiet", this.quiet);
    }
    if (!parseResult.hasMatchedOption("--verbose")) {
      this.verbose = config.booleanValue("verbose", this.verbose);
    }
  }

  private static DataSource createDataSource(
      DbDialect dialect, String url, String username, String secret) throws SQLException {
    return switch (dialect.id()) {
      case POSTGRESQL -> {
        PGSimpleDataSource ds = new PGSimpleDataSource();
        ds.setUrl(url);
        ds.setUser(username);
        ds.setPassword(secret);
        yield ds;
      }
      case MYSQL -> {
        MysqlDataSource ds = new MysqlDataSource();
        ds.setURL(url);
        ds.setUser(username);
        ds.setPassword(secret);
        yield ds;
      }
      case MARIADB -> {
        MariaDbDataSource ds = new MariaDbDataSource();
        ds.setUrl(url);
        ds.setUser(username);
        ds.setPassword(secret);
        yield ds;
      }
    };
  }

  private record WatermarkSpec(String defaultColumn, Map<String, String> tableOverrides) {}
}
