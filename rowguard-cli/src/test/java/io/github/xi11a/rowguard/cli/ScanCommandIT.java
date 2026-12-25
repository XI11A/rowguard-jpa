package io.github.xi11a.rowguard.cli;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

@Testcontainers
class ScanCommandIT {

  private static final String CLI_TEST_ROLE = "rowguard_cli_ro";
  private static final String CLI_TEST_SECRET = "cli_Secr3t_Password_987";

  @Container
  static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer("postgres:16-alpine")
          .withDatabaseName("rowguard_demo")
          .withUsername("rowguard_admin")
          .withPassword("rowguard_admin")
          .withCopyFileToContainer(
              MountableFile.forHostPath(resolveRepoPath("rowguard-demo/seed.sql")),
              "/docker-entrypoint-initdb.d/01-seed.sql");

  @Container
  static final MySQLContainer MYSQL =
      new MySQLContainer("mysql:8.4")
          .withDatabaseName("rowguard_demo")
          .withUsername("rowguard_admin")
          .withPassword("rowguard_admin")
          .withCopyFileToContainer(
              MountableFile.forHostPath(resolveRepoPath("rowguard-demo/seed-mysql.sql")),
              "/docker-entrypoint-initdb.d/01-seed.sql");

  @TempDir Path tempDir;

  @BeforeAll
  static void createDistinctReadOnlyRole() throws SQLException {
    try (Connection conn =
            DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        Statement stmt = conn.createStatement()) {
      stmt.execute("CREATE ROLE " + CLI_TEST_ROLE + " LOGIN PASSWORD '" + CLI_TEST_SECRET + "'");
      stmt.execute("GRANT USAGE ON SCHEMA public TO " + CLI_TEST_ROLE);
      stmt.execute("GRANT SELECT ON ALL TABLES IN SCHEMA public TO " + CLI_TEST_ROLE);
    }
  }

  @Test
  void scanExits1OnFindingsWritesReportsAndNeverPrintsPassword() throws IOException {
    Path jsonOut = tempDir.resolve("out/report.json");
    Path htmlOut = tempDir.resolve("out/report.html");
    Path pwFile = tempDir.resolve("pg.pass");
    Files.writeString(pwFile, CLI_TEST_SECRET + "\n");

    RunResult run =
        runCli(
            Map.of(),
            "scan",
            "--classes",
            resolveRepoPath("rowguard-demo/target/classes").toString(),
            "--jdbc-url",
            POSTGRES.getJdbcUrl(),
            "--user",
            CLI_TEST_ROLE,
            "--password-file",
            pwFile.toString(),
            "--json",
            jsonOut.toString(),
            "--report",
            htmlOut.toString());

    assertThat(run.exitCode()).isEqualTo(1);
    assertThat(run.out())
        .contains("RG001")
        .contains("RG005")
        .contains("FAIL: 18 bad row(s)")
        .contains(jsonOut.toString())
        .contains(htmlOut.toString())
        .doesNotContain(CLI_TEST_SECRET);
    assertThat(run.err()).doesNotContain(CLI_TEST_SECRET);

    assertThat(Files.readString(jsonOut))
        .contains("\"totalBadRows\" : 4")
        .doesNotContain(CLI_TEST_SECRET);
    assertThat(Files.readString(htmlOut))
        .contains("<script id=\"rowguard-data\" type=\"application/json\">")
        .doesNotContain(CLI_TEST_SECRET);
  }

  @Test
  void failOnThresholdsAndExclusionsReturnExpectedExitCodes0And1() {
    String classesDir = resolveRepoPath("rowguard-demo/target/classes").toString();

    RunResult failOnNone =
        runCli(
            Map.of("RG_PW", CLI_TEST_SECRET),
            "scan",
            "--classes",
            classesDir,
            "--jdbc-url",
            POSTGRES.getJdbcUrl(),
            "--user",
            CLI_TEST_ROLE,
            "--password-env",
            "RG_PW",
            "--fail-on",
            "none");
    assertThat(failOnNone.exitCode()).isZero();

    RunResult warningOnlyWithErrorThreshold =
        runCli(
            Map.of("RG_PW", CLI_TEST_SECRET),
            "scan",
            "--classes",
            classesDir,
            "--jdbc-url",
            POSTGRES.getJdbcUrl(),
            "--user",
            CLI_TEST_ROLE,
            "--password-env",
            "RG_PW",
            "--rules",
            "RG004",
            "--fail-on",
            "error");
    assertThat(warningOnlyWithErrorThreshold.exitCode()).isZero();

    RunResult warningOnlyWithWarningThreshold =
        runCli(
            Map.of("RG_PW", CLI_TEST_SECRET),
            "scan",
            "--classes",
            classesDir,
            "--jdbc-url",
            POSTGRES.getJdbcUrl(),
            "--user",
            CLI_TEST_ROLE,
            "--password-env",
            "RG_PW",
            "--rules",
            "RG004",
            "--fail-on",
            "warning");
    assertThat(warningOnlyWithWarningThreshold.exitCode()).isEqualTo(1);

    RunResult cleanAfterExclusions =
        runCli(
            Map.of("RG_PW", CLI_TEST_SECRET),
            "scan",
            "--classes",
            classesDir,
            "--jdbc-url",
            POSTGRES.getJdbcUrl(),
            "--user",
            CLI_TEST_ROLE,
            "--password-env",
            "RG_PW",
            "--exclude-table",
            "employees",
            "--exclude-table",
            "leave_requests");
    assertThat(cleanAfterExclusions.exitCode()).isZero();
    assertThat(cleanAfterExclusions.out()).contains("PASS: 0 bad rows");
  }

  @Test
  void redactValuesReplacesObservedValuesAndWarnsOnInlinePassword() throws IOException {
    Path jsonOut = tempDir.resolve("redacted.json");
    RunResult run =
        runCli(
            Map.of(),
            "scan",
            "--classes",
            resolveRepoPath("rowguard-demo/target/classes").toString(),
            "--jdbc-url",
            POSTGRES.getJdbcUrl(),
            "--user",
            CLI_TEST_ROLE,
            "--password",
            CLI_TEST_SECRET,
            "--redact-values",
            "--json",
            jsonOut.toString());

    assertThat(run.exitCode()).isEqualTo(1);
    assertThat(run.err()).contains("WARNING:").doesNotContain(CLI_TEST_SECRET);
    assertThat(run.out()).doesNotContain(CLI_TEST_SECRET);
    assertThat(Files.readString(jsonOut))
        .contains("\"valuesRedacted\" : true")
        .contains("«redacted»")
        .doesNotContain("ON_SABBATICAL");
  }

  @Test
  void runtimeFailuresReturnExitCode3WithoutLeakingCredentials() {
    String classesDir = resolveRepoPath("rowguard-demo/target/classes").toString();

    RunResult badDb =
        runCli(
            Map.of("RG_PW", CLI_TEST_SECRET),
            "scan",
            "--classes",
            classesDir,
            "--jdbc-url",
            "jdbc:postgresql://localhost:1/" + "rowguard_demo?password=" + CLI_TEST_SECRET,
            "--user",
            CLI_TEST_ROLE,
            "--password-env",
            "RG_PW");
    assertThat(badDb.exitCode()).isEqualTo(3);
    assertThat(badDb.err())
        .contains("Runtime error:")
        .contains("password=[REDACTED]")
        .doesNotContain(CLI_TEST_SECRET);

    RunResult missingClasses =
        runCli(
            Map.of("RG_PW", CLI_TEST_SECRET),
            "scan",
            "--classes",
            tempDir.resolve("does-not-exist").toString(),
            "--jdbc-url",
            POSTGRES.getJdbcUrl(),
            "--user",
            CLI_TEST_ROLE,
            "--password-env",
            "RG_PW");
    assertThat(missingClasses.exitCode()).isEqualTo(3);
    assertThat(missingClasses.err()).doesNotContain(CLI_TEST_SECRET);
  }

  @Test
  void includeOptInAndRulesAllEnableRg010InMeta() throws IOException {
    String classesDir = resolveRepoPath("rowguard-demo/target/classes").toString();
    Path defaultJson = tempDir.resolve("default.json");
    Path optInJson = tempDir.resolve("optin.json");

    RunResult defaultRun =
        runCli(
            Map.of("RG_PW", CLI_TEST_SECRET),
            "scan",
            "--classes",
            classesDir,
            "--jdbc-url",
            POSTGRES.getJdbcUrl(),
            "--user",
            CLI_TEST_ROLE,
            "--password-env",
            "RG_PW",
            "--json",
            defaultJson.toString());
    assertThat(defaultRun.exitCode()).isEqualTo(1);
    assertThat(Files.readString(defaultJson)).contains("\"RG009\"").doesNotContain("\"RG010\"");

    RunResult optInRun =
        runCli(
            Map.of("RG_PW", CLI_TEST_SECRET),
            "scan",
            "--classes",
            classesDir,
            "--jdbc-url",
            POSTGRES.getJdbcUrl(),
            "--user",
            CLI_TEST_ROLE,
            "--password-env",
            "RG_PW",
            "--include-opt-in",
            "--json",
            optInJson.toString());
    assertThat(optInRun.exitCode()).isEqualTo(1);
    assertThat(Files.readString(optInJson)).contains("\"RG010\"");
  }

  @Test
  void configFileAndExcludeColumnWorkEndToEnd() throws IOException {
    String classesDir = resolveRepoPath("rowguard-demo/target/classes").toString();
    Path configOut = tempDir.resolve("config-scan.json");
    Path configFile = tempDir.resolve("rowguard.properties");
    Files.writeString(
        configFile,
        """
        classes = %s
        jdbcUrl = %s
        user = %s
        passwordEnv = RG_PW
        excludeColumns = departments.*, leave_requests.*, employees.status, employees.grade
        failOn = error
        """
            .formatted(classesDir, POSTGRES.getJdbcUrl(), CLI_TEST_ROLE));

    // Only employees.bio (RG005 WARNING) remains un-excluded; failOn=error in config -> exit 0!
    // Overriding failOn=warning on CLI flips exit code to 1, proving CLI overrides config.
    RunResult fromConfig =
        runCli(
            Map.of("RG_PW", CLI_TEST_SECRET),
            "scan",
            "--config",
            configFile.toString(),
            "--json",
            configOut.toString());
    assertThat(fromConfig.exitCode()).isZero();
    assertThat(Files.readString(configOut))
        .contains("\"ruleId\" : \"RG005\"")
        .doesNotContain("\"ruleId\" : \"RG001\"")
        .doesNotContain("\"ruleId\" : \"RG003\"");

    RunResult cliOverride =
        runCli(
            Map.of("RG_PW", CLI_TEST_SECRET),
            "scan",
            "--config",
            configFile.toString(),
            "--fail-on",
            "warning");
    assertThat(cliOverride.exitCode()).isEqualTo(1);
  }

  @Test
  void scansMySqlDemoWithSeedMysqlSql() throws IOException {
    String classesDir = resolveRepoPath("rowguard-demo/target/classes").toString();
    Path jsonOut = tempDir.resolve("mysql-demo.json");

    RunResult run =
        runCli(
            Map.of("RG_PW", "rowguard_ro"),
            "scan",
            "--classes",
            classesDir,
            "--jdbc-url",
            MYSQL.getJdbcUrl(),
            "--user",
            "rowguard_ro",
            "--password-env",
            "RG_PW",
            "--json",
            jsonOut.toString());

    assertThat(run.exitCode()).isEqualTo(1);
    assertThat(run.out()).contains("FAIL: 18 bad row(s)");
    assertThat(Files.readString(jsonOut))
        .contains("\"databaseProduct\" : \"MySQL\"")
        .contains("\"schema\" : \"rowguard_demo\"")
        .contains("\"ruleId\" : \"RG001\"")
        .contains("\"ruleId\" : \"RG005\"");

    RunResult withDefaultLen =
        runCli(
            Map.of("RG_PW", "rowguard_ro"),
            "scan",
            "--classes",
            classesDir,
            "--jdbc-url",
            MYSQL.getJdbcUrl(),
            "--user",
            "rowguard_ro",
            "--password-env",
            "RG_PW",
            "--assume-default-length");
    assertThat(withDefaultLen.exitCode()).isEqualTo(1);
    assertThat(withDefaultLen.out()).contains("FAIL: 19 bad row(s)");
  }

  private static RunResult runCli(Map<String, String> env, String... args) {
    StringWriter out = new StringWriter();
    StringWriter err = new StringWriter();
    int code = RowGuardCli.execute(args, env::get, new PrintWriter(out), new PrintWriter(err));
    return new RunResult(code, out.toString(), err.toString());
  }

  private static Path resolveRepoPath(String relativePath) {
    Path repoRoot =
        Files.isDirectory(Path.of("../rowguard-demo"))
            ? Path.of("..").toAbsolutePath().normalize()
            : Path.of(".").toAbsolutePath().normalize();
    return repoRoot.resolve(relativePath).normalize();
  }

  private record RunResult(int exitCode, String out, String err) {}
}
