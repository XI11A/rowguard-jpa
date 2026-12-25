package io.github.xi11a.rowguard.cli;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RowGuardCliTest {

  @TempDir Path tempDir;

  @Test
  void rulesCommandPrintsAllRules() {
    RunResult run = runCli(Map.of(), "rules");
    assertThat(run.exitCode()).isZero();
    assertThat(run.out())
        .contains("RG001")
        .contains("RG002")
        .contains("RG003")
        .contains("RG004")
        .contains("RG005")
        .contains("RG006")
        .contains("RG007")
        .contains("RG008")
        .contains("RG009")
        .contains("RG010")
        .contains("UNKNOWN_ENUM_STRING")
        .contains("NUMERIC_OVERFLOW")
        .contains("INVALID_UUID")
        .contains("INVALID_TEMPORAL_FORMAT")
        .contains("INVALID_JSON_SHAPE")
        .contains("ORPHAN_FOREIGN_KEY")
        .contains("[opt-in]");
  }

  @Test
  void explainCommandPrintsRuleDocumentationAndRejectsUnknownRule() throws IOException {
    Path repoRoot =
        Files.isDirectory(Path.of("../docs/rules"))
            ? Path.of("..").toAbsolutePath().normalize()
            : Path.of(".").toAbsolutePath().normalize();

    for (String id :
        new String[] {
          "rg001", "RG002", "RG003", "RG004", "RG005", "RG006", "RG007", "RG008", "RG009", "RG010"
        }) {
      RunResult run = runCli(Map.of(), "explain", id);
      assertThat(run.exitCode()).isZero();
      String canonicalId = id.toUpperCase();
      assertThat(run.out()).contains(canonicalId);
      String docText = Files.readString(repoRoot.resolve("docs/rules/" + canonicalId + ".md"));
      assertThat(run.out().stripTrailing()).isEqualTo(docText.stripTrailing());
    }

    RunResult unknown = runCli(Map.of(), "explain", "RG999");
    assertThat(unknown.exitCode()).isEqualTo(2);
    assertThat(unknown.err()).contains("Unknown rule ID");
  }

  @Test
  void versionAndMissingSubcommandBehaveAsSpecified() {
    RunResult version = runCli(Map.of(), "--version");
    assertThat(version.exitCode()).isZero();
    assertThat(version.out()).contains("rowguard-jpa");

    RunResult bare = runCli(Map.of());
    assertThat(bare.exitCode()).isEqualTo(2);
  }

  @Test
  void invalidScanArgumentsReturnExitCode2() {
    RunResult missingArgs = runCli(Map.of(), "scan");
    assertThat(missingArgs.exitCode()).isEqualTo(2);

    RunResult badFailOn =
        runCli(
            Map.of("DB_PW", "secret"),
            "scan",
            "--classes",
            tempDir.toString(),
            "--jdbc-url",
            "jdbc:postgresql://localhost:5432/db",
            "--user",
            "u",
            "--password-env",
            "DB_PW",
            "--fail-on",
            "fatal");
    assertThat(badFailOn.exitCode()).isEqualTo(2);
    assertThat(badFailOn.err()).contains("Invalid --fail-on").doesNotContain("secret");

    RunResult badProp =
        runCli(
            Map.of("DB_PW", "secret"),
            "scan",
            "--classes",
            tempDir.toString(),
            "--jdbc-url",
            "jdbc:postgresql://localhost:5432/db",
            "--user",
            "u",
            "--password-env",
            "DB_PW",
            "--hibernate-property",
            "missingEquals");
    assertThat(badProp.exitCode()).isEqualTo(2);
    assertThat(badProp.err()).contains("--hibernate-property").doesNotContain("secret");

    RunResult badSince =
        runCli(
            Map.of("DB_PW", "secret"),
            "scan",
            "--classes",
            tempDir.toString(),
            "--jdbc-url",
            "jdbc:postgresql://localhost:5432/db",
            "--user",
            "u",
            "--password-env",
            "DB_PW",
            "--changed-since",
            "not-an-instant",
            "--watermark-column",
            "updated_at");
    assertThat(badSince.exitCode()).isEqualTo(2);
    assertThat(badSince.err()).contains("--changed-since").doesNotContain("secret");

    RunResult missingWatermark =
        runCli(
            Map.of("DB_PW", "secret"),
            "scan",
            "--classes",
            tempDir.toString(),
            "--jdbc-url",
            "jdbc:postgresql://localhost:5432/db",
            "--user",
            "u",
            "--password-env",
            "DB_PW",
            "--changed-since",
            "2026-12-01T00:00:00Z");
    assertThat(missingWatermark.exitCode()).isEqualTo(2);
    assertThat(missingWatermark.err()).contains("--watermark-column").doesNotContain("secret");
  }

  @Test
  void passwordResolverEnforcesSingleValidSourceAndNeverEchoesSecret() throws IOException {
    StringWriter errBuf = new StringWriter();
    PrintWriter err = new PrintWriter(errBuf);

    String fromEnv =
        PasswordResolver.resolve(
            "PG_PASS", null, null, Map.of("PG_PASS", "super_secret_env")::get, err);
    assertThat(fromEnv).isEqualTo("super_secret_env");
    assertThat(errBuf.toString()).isEmpty();

    Path pwFile = tempDir.resolve("pw.txt");
    Files.writeString(pwFile, "file_secret_value\n");
    String fromFile = PasswordResolver.resolve(null, pwFile, null, k -> null, err);
    assertThat(fromFile).isEqualTo("file_secret_value");

    String inline = PasswordResolver.resolve(null, null, "cli_secret_value", k -> null, err);
    assertThat(inline).isEqualTo("cli_secret_value");
    assertThat(errBuf.toString())
        .contains("WARNING:")
        .contains("--password-env")
        .doesNotContain("cli_secret_value");

    RunResult missingPw =
        runCli(
            Map.of(),
            "scan",
            "--classes",
            tempDir.toString(),
            "--jdbc-url",
            "jdbc:postgresql://localhost:5432/db",
            "--user",
            "u");
    assertThat(missingPw.exitCode()).isEqualTo(2);
    assertThat(missingPw.err()).contains("Missing database password");

    RunResult unsetEnv =
        runCli(
            Map.of(),
            "scan",
            "--classes",
            tempDir.toString(),
            "--jdbc-url",
            "jdbc:postgresql://localhost:5432/db",
            "--user",
            "u",
            "--password-env",
            "MISSING_VAR");
    assertThat(unsetEnv.exitCode()).isEqualTo(2);
    assertThat(unsetEnv.err()).contains("MISSING_VAR");
  }

  @Test
  void jdbcUrlSanitizerMasksPasswordsAndUserinfo() {
    String raw =
        "jdbc:postgresql://alice:s3cr3t@db.internal:5432/app?ssl=true&password=topsecret&user=alice";
    assertThat(JdbcUrlSanitizer.sanitizeUrl(raw))
        .doesNotContain("s3cr3t")
        .doesNotContain("topsecret")
        .contains("alice:[REDACTED]@db.internal")
        .contains("password=[REDACTED]");

    assertThat(
            JdbcUrlSanitizer.sanitizeMessage("Connection failed with mySecret123", "mySecret123"))
        .doesNotContain("mySecret123")
        .contains("[REDACTED]");
  }

  private static RunResult runCli(Map<String, String> env, String... args) {
    StringWriter out = new StringWriter();
    StringWriter err = new StringWriter();
    int code = RowGuardCli.execute(args, env::get, new PrintWriter(out), new PrintWriter(err));
    return new RunResult(code, out.toString(), err.toString());
  }

  private record RunResult(int exitCode, String out, String err) {}
}
