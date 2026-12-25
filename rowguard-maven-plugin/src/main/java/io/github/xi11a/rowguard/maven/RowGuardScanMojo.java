package io.github.xi11a.rowguard.maven;

import com.mysql.cj.jdbc.MysqlDataSource;
import io.github.xi11a.rowguard.RowGuard;
import io.github.xi11a.rowguard.dialect.DbDialect;
import io.github.xi11a.rowguard.dialect.DialectRegistry;
import io.github.xi11a.rowguard.mapping.NamingStrategyOption;
import io.github.xi11a.rowguard.model.ColumnSummary;
import io.github.xi11a.rowguard.model.ScanResult;
import io.github.xi11a.rowguard.model.Severity;
import io.github.xi11a.rowguard.report.ConsoleReporter;
import io.github.xi11a.rowguard.report.ConsoleReporter.AnsiMode;
import io.github.xi11a.rowguard.report.HtmlReporter;
import io.github.xi11a.rowguard.report.JsonReporter;
import io.github.xi11a.rowguard.rule.Rule;
import io.github.xi11a.rowguard.rule.Rules;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import javax.sql.DataSource;
import org.apache.maven.artifact.DependencyResolutionRequiredException;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.plugins.annotations.ResolutionScope;
import org.apache.maven.project.MavenProject;
import org.mariadb.jdbc.MariaDbDataSource;
import org.postgresql.ds.PGSimpleDataSource;

/**
 * Maven goal ({@code rowguard:scan}) that validates PostgreSQL, MySQL, or MariaDB rows against
 * compiled JPA/Hibernate entities during the {@code verify} phase.
 */
@Mojo(
    name = "scan",
    defaultPhase = LifecyclePhase.VERIFY,
    requiresDependencyResolution = ResolutionScope.COMPILE_PLUS_RUNTIME,
    threadSafe = true)
public class RowGuardScanMojo extends AbstractMojo {

  @Parameter(defaultValue = "${project}", readonly = true, required = true)
  MavenProject project;

  @Parameter(property = "rowguard.skip", defaultValue = "false")
  boolean skip;

  @Parameter List<File> classesDirectories = new ArrayList<>();

  @Parameter(property = "rowguard.jdbcUrl")
  String jdbcUrl;

  @Parameter(property = "rowguard.user")
  String user;

  @Parameter(property = "rowguard.passwordEnv")
  String passwordEnv;

  @Parameter(property = "rowguard.passwordFile")
  File passwordFile;

  @Parameter(property = "rowguard.password")
  String password;

  @Parameter(property = "rowguard.schema")
  String schema;

  @Parameter(property = "rowguard.namingStrategy", defaultValue = "spring")
  String namingStrategy = "spring";

  @Parameter Map<String, String> hibernateProperties = new LinkedHashMap<>();

  @Parameter(property = "rowguard.rules", defaultValue = "default")
  String rules = "default";

  @Parameter(property = "rowguard.includeOptIn", defaultValue = "false")
  boolean includeOptIn;

  @Parameter List<String> excludeEntities = new ArrayList<>();

  @Parameter List<String> excludeTables = new ArrayList<>();

  @Parameter List<String> excludeColumns = new ArrayList<>();

  @Parameter(property = "rowguard.maxFindingsPerRule", defaultValue = "100")
  int maxFindingsPerRule = 100;

  @Parameter(property = "rowguard.statementTimeoutSeconds", defaultValue = "30")
  int statementTimeoutSeconds = 30;

  @Parameter(property = "rowguard.assumeDefaultLength", defaultValue = "false")
  boolean assumeDefaultLength;

  @Parameter(property = "rowguard.redactValues", defaultValue = "false")
  boolean redactValues;

  @Parameter(property = "rowguard.changedSince")
  String changedSince;

  @Parameter(property = "rowguard.watermarkColumn")
  String watermarkColumn;

  @Parameter Map<String, String> tableWatermarkColumns = new LinkedHashMap<>();

  @Parameter(property = "rowguard.htmlReport")
  File htmlReport;

  @Parameter(property = "rowguard.jsonReport")
  File jsonReport;

  @Parameter(property = "rowguard.failOn", defaultValue = "error")
  String failOn = "error";

  private final Function<String, String> envLookup;

  /** Creates the {@link RowGuardScanMojo} using {@link System#getenv(String)}. */
  public RowGuardScanMojo() {
    this(System::getenv);
  }

  RowGuardScanMojo(Function<String, String> envLookup) {
    this.envLookup = Objects.requireNonNull(envLookup, "envLookup must not be null");
  }

  @Override
  public void execute() throws MojoExecutionException, MojoFailureException {
    if (skip) {
      getLog().info("Skipping rowguard:scan because rowguard.skip=true.");
      return;
    }

    String resolvedPassword = null;
    try {
      DbDialect dialect;
      try {
        dialect = DialectRegistry.forJdbcUrl(jdbcUrl);
      } catch (IllegalArgumentException | UnsupportedOperationException ex) {
        throw new IllegalArgumentException(
            "jdbcUrl must use a supported dialect (jdbc:postgresql:, jdbc:mysql:, or jdbc:mariadb:): "
                + ex.getMessage(),
            ex);
      }
      if (user == null || user.isBlank()) {
        throw new IllegalArgumentException("user must not be blank.");
      }
      if (maxFindingsPerRule <= 0) {
        throw new IllegalArgumentException("maxFindingsPerRule must be positive.");
      }
      if (statementTimeoutSeconds <= 0) {
        throw new IllegalArgumentException("statementTimeoutSeconds must be positive.");
      }

      List<Path> scanPaths = resolveScanPaths();
      if (scanPaths.isEmpty()) {
        throw new IllegalArgumentException(
            "No existing compiled classes directories found to scan.");
      }
      List<Path> extraClasspath = resolveExtraClasspath(scanPaths);

      FailOnThreshold failThreshold = FailOnThreshold.parse(failOn);
      List<Rule> enabledRules = parseRules(rules);
      NamingStrategyOption namingOption = NamingStrategyOption.parse(namingStrategy);
      Instant changedSinceInstant = parseChangedSince(changedSince);
      if (changedSinceInstant != null
          && (watermarkColumn == null || watermarkColumn.isBlank())
          && (tableWatermarkColumns == null || tableWatermarkColumns.isEmpty())) {
        throw new IllegalArgumentException(
            "watermarkColumn or tableWatermarkColumns is required when changedSince is set.");
      }

      Path pwFilePath = passwordFile == null ? null : passwordFile.toPath();
      resolvedPassword =
          MavenCredentialSupport.resolvePassword(
              passwordEnv, pwFilePath, password, envLookup, msg -> getLog().warn(msg));

      DataSource dataSource = createDataSource(dialect, jdbcUrl, user, resolvedPassword);

      RowGuard.Builder builder =
          RowGuard.builder()
              .scanPaths(scanPaths)
              .extraClasspath(extraClasspath)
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
        if (watermarkColumn != null && !watermarkColumn.isBlank()) {
          builder.watermarkColumn(watermarkColumn);
        }
        if (tableWatermarkColumns != null) {
          for (Map.Entry<String, String> entry : tableWatermarkColumns.entrySet()) {
            builder.watermarkColumn(entry.getKey(), entry.getValue());
          }
        }
      }
      if (hibernateProperties != null) {
        for (Map.Entry<String, String> entry : hibernateProperties.entrySet()) {
          builder.hibernateProperty(entry.getKey(), entry.getValue());
        }
      }
      if (excludeEntities != null) {
        for (String glob : excludeEntities) {
          builder.excludeEntity(glob);
        }
      }
      if (excludeTables != null) {
        for (String glob : excludeTables) {
          builder.excludeTable(glob);
        }
      }
      if (excludeColumns != null) {
        for (String glob : excludeColumns) {
          builder.excludeColumn(glob);
        }
      }

      ScanResult result = builder.build().scan();

      List<Path> writtenReports = new ArrayList<>();
      if (jsonReport != null) {
        Path outPath = jsonReport.toPath();
        new JsonReporter().write(result, outPath);
        writtenReports.add(outPath);
      }
      if (htmlReport != null) {
        Path outPath = htmlReport.toPath();
        new HtmlReporter().write(result, outPath);
        writtenReports.add(outPath);
      }

      String formatted =
          new ConsoleReporter(AnsiMode.NEVER, false, false, writtenReports).format(result);
      for (String line : formatted.split("\\R")) {
        getLog().info(line);
      }

      boolean shouldFail =
          switch (failThreshold) {
            case ERROR -> result.hasFindingsAtOrAbove(Severity.ERROR);
            case WARNING -> result.hasFindingsAtOrAbove(Severity.WARNING);
            case NONE -> false;
          };
      if (shouldFail) {
        long totalBadRows =
            result.summaries().stream().mapToLong(ColumnSummary::totalBadRows).sum();
        throw new MojoFailureException(
            "rowguard:scan detected "
                + totalBadRows
                + " bad row(s) meeting failOn="
                + failThreshold.name().toLowerCase(Locale.ROOT)
                + ".");
      }
    } catch (MojoFailureException ex) {
      throw ex;
    } catch (IllegalArgumentException | DependencyResolutionRequiredException ex) {
      throw new MojoExecutionException(
          MavenCredentialSupport.sanitizeMessage(ex.getMessage(), resolvedPassword), ex);
    } catch (IOException | SQLException | RuntimeException | LinkageError ex) {
      throw new MojoExecutionException(
          MavenCredentialSupport.sanitizeMessage(
              "rowguard:scan failed for "
                  + MavenCredentialSupport.sanitizeUrl(jdbcUrl)
                  + ": "
                  + ex.getMessage(),
              resolvedPassword),
          ex);
    }
  }

  private List<Path> resolveScanPaths() {
    List<Path> resolved = new ArrayList<>();
    if (classesDirectories != null && !classesDirectories.isEmpty()) {
      for (File dir : classesDirectories) {
        if (dir != null && dir.exists()) {
          resolved.add(dir.toPath().toAbsolutePath().normalize());
        }
      }
      return resolved;
    }
    if (project != null
        && project.getBuild() != null
        && project.getBuild().getOutputDirectory() != null) {
      Path outputDir =
          Path.of(project.getBuild().getOutputDirectory()).toAbsolutePath().normalize();
      if (Files.exists(outputDir)) {
        resolved.add(outputDir);
      }
    }
    return resolved;
  }

  private List<Path> resolveExtraClasspath(List<Path> scanPaths)
      throws DependencyResolutionRequiredException {
    if (project == null) {
      return List.of();
    }
    Set<Path> unique = new LinkedHashSet<>();
    List<String> elements = new ArrayList<>();
    List<String> compileElements = project.getCompileClasspathElements();
    if (compileElements != null) {
      elements.addAll(compileElements);
    }
    List<String> runtimeElements = project.getRuntimeClasspathElements();
    if (runtimeElements != null) {
      elements.addAll(runtimeElements);
    }
    for (String raw : elements) {
      if (raw != null && !raw.isBlank()) {
        Path path = Path.of(raw).toAbsolutePath().normalize();
        if (Files.exists(path) && !scanPaths.contains(path)) {
          unique.add(path);
        }
      }
    }
    return List.copyOf(unique);
  }

  private static Instant parseChangedSince(String raw) {
    if (raw == null) {
      return null;
    }
    if (raw.isBlank()) {
      throw new IllegalArgumentException("changedSince must not be blank.");
    }
    try {
      return Instant.parse(raw.trim());
    } catch (DateTimeParseException ex) {
      throw new IllegalArgumentException(
          "Invalid changedSince timestamp '"
              + raw
              + "'. Expected ISO-8601 UTC instant (e.g. 2026-12-01T00:00:00Z).",
          ex);
    }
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
          "rules must list at least one rule ID, 'default', or 'all'.");
    }
    return Rules.byIds(ids);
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

  private enum FailOnThreshold {
    ERROR,
    WARNING,
    NONE;

    static FailOnThreshold parse(String raw) {
      if (raw == null || raw.isBlank()) {
        return ERROR;
      }
      return switch (raw.trim().toLowerCase(Locale.ROOT)) {
        case "error" -> ERROR;
        case "warning" -> WARNING;
        case "none" -> NONE;
        default ->
            throw new IllegalArgumentException(
                "Invalid failOn value '" + raw + "'. Expected error, warning, or none.");
      };
    }
  }
}
