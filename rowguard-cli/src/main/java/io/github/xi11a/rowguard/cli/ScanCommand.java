package io.github.xi11a.rowguard.cli;

import io.github.xi11a.rowguard.RowGuard;
import io.github.xi11a.rowguard.cli.RowGuardCli.RuntimeFailureException;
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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.function.Function;
import org.postgresql.ds.PGSimpleDataSource;
import picocli.CommandLine.Command;
import picocli.CommandLine.ExitCode;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.ParameterException;
import picocli.CommandLine.Spec;

/**
 * Scans a PostgreSQL database against compiled JPA/Hibernate entity classes and emits console,
 * JSON, and/or HTML reports.
 */
@Command(
    name = "scan",
    mixinStandardHelpOptions = true,
    description = "Scan PostgreSQL rows against JPA/Hibernate entity mappings.")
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
      names = "--classes",
      required = true,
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
      required = true,
      paramLabel = "<url>",
      description = "PostgreSQL JDBC URL (for example jdbc:postgresql://localhost:5432/db).")
  private String jdbcUrl;

  @Option(
      names = "--user",
      required = true,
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
      defaultValue = "public",
      paramLabel = "<name>",
      description =
          "Default PostgreSQL schema when an entity omits @Table(schema). Default: ${DEFAULT-VALUE}.")
  private String schema = "public";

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
    String resolvedPassword;

    try {
      if (quiet && verbose) {
        throw new IllegalArgumentException("--quiet and --verbose cannot be used together.");
      }
      if (jdbcUrl == null || !jdbcUrl.startsWith("jdbc:postgresql:")) {
        throw new IllegalArgumentException(
            "--jdbc-url must be a PostgreSQL JDBC URL starting with 'jdbc:postgresql:'.");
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
      failOnThreshold = FailOn.parse(failOn);
      enabledRules = parseRules(rulesOption);
      namingOption = NamingStrategyOption.parse(namingStrategy);
      parsedHibernateProps = parseHibernateProperties(hibernateProperties);
      resolvedPassword =
          PasswordResolver.resolve(passwordEnv, passwordFile, password, envLookup, err);
    } catch (IllegalArgumentException ex) {
      throw new ParameterException(spec.commandLine(), ex.getMessage(), ex);
    }

    ScanResult result;
    try {
      PGSimpleDataSource dataSource = new PGSimpleDataSource();
      dataSource.setUrl(jdbcUrl);
      dataSource.setUser(user);
      dataSource.setPassword(resolvedPassword);

      RowGuard.Builder builder =
          RowGuard.builder()
              .scanPaths(classes)
              .extraClasspath(classpath)
              .dataSource(dataSource)
              .schema(schema)
              .namingStrategy(namingOption)
              .rules(enabledRules)
              .includeOptInRules(includeOptIn)
              .maxFindingsPerRule(maxFindingsPerRule)
              .statementTimeoutSeconds(statementTimeoutSeconds)
              .assumeDefaultLength(assumeDefaultLength)
              .redactValues(redactValues);

      for (Map.Entry<String, String> entry : parsedHibernateProps.entrySet()) {
        builder.hibernateProperty(entry.getKey(), entry.getValue());
      }
      for (String glob : excludeEntities) {
        builder.excludeEntity(glob);
      }
      for (String glob : excludeTables) {
        builder.excludeTable(glob);
      }

      result = builder.build().scan();
    } catch (RuntimeException | LinkageError ex) {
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
}
