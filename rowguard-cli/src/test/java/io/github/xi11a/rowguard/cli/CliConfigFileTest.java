package io.github.xi11a.rowguard.cli;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CliConfigFileTest {

  @TempDir Path tempDir;

  @Test
  void loadsSupportedPropertiesAndHibernateOverrides() throws IOException {
    Path config = tempDir.resolve("rowguard.properties");
    Files.writeString(
        config,
        """
        classes = target/classes, target/other-classes
        jdbc-url = jdbc:postgresql://localhost:5432/app
        user = rowguard_ro
        passwordEnv = RG_PW
        schema = hr
        naming-strategy = jpa
        rules = RG001,RG003
        includeOptIn = true
        exclude-entity = Audit*
        exclude-table = legacy_*
        exclude-column = *.notes, Employee.legacy_code
        max-findings-per-rule = 25
        statement-timeout = 45
        assume-default-length = true
        redact-values = true
        changed-since = 2026-12-01T00:00:00Z
        watermark-column = updated_at, employees=modified_at
        fail-on = warning
        hibernate.default_batch_fetch_size = 32
        """);

    CliConfigFile loaded = CliConfigFile.load(config);
    assertThat(loaded.pathListValue("classes"))
        .containsExactly(Path.of("target/classes"), Path.of("target/other-classes"));
    assertThat(loaded.stringValue("jdbcUrl")).isEqualTo("jdbc:postgresql://localhost:5432/app");
    assertThat(loaded.stringValue("user")).isEqualTo("rowguard_ro");
    assertThat(loaded.stringValue("passwordEnv")).isEqualTo("RG_PW");
    assertThat(loaded.stringValue("schema")).isEqualTo("hr");
    assertThat(loaded.stringValue("namingStrategy")).isEqualTo("jpa");
    assertThat(loaded.stringValue("rules")).isEqualTo("RG001,RG003");
    assertThat(loaded.booleanValue("includeOptIn", false)).isTrue();
    assertThat(loaded.listValue("excludeEntities")).containsExactly("Audit*");
    assertThat(loaded.listValue("excludeTables")).containsExactly("legacy_*");
    assertThat(loaded.listValue("excludeColumns"))
        .containsExactly("*.notes", "Employee.legacy_code");
    assertThat(loaded.intValue("maxFindingsPerRule", 100)).isEqualTo(25);
    assertThat(loaded.intValue("statementTimeout", 30)).isEqualTo(45);
    assertThat(loaded.booleanValue("assumeDefaultLength", false)).isTrue();
    assertThat(loaded.booleanValue("redactValues", false)).isTrue();
    assertThat(loaded.stringValue("changedSince")).isEqualTo("2026-12-01T00:00:00Z");
    assertThat(loaded.listValue("watermarkColumns"))
        .containsExactly("updated_at", "employees=modified_at");
    assertThat(loaded.stringValue("failOn")).isEqualTo("warning");
    assertThat(loaded.hibernateProperties()).containsEntry("default_batch_fetch_size", "32");
  }

  @Test
  void rejectsUnknownKeysInvalidValuesAndMissingFile() throws IOException {
    assertThatThrownBy(() -> CliConfigFile.load(tempDir.resolve("missing.properties")))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("does not exist");

    Path badKey = tempDir.resolve("bad-key.properties");
    Files.writeString(badKey, "unknownSetting = foo\n");
    assertThatThrownBy(() -> CliConfigFile.load(badKey))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("Unknown configuration key");

    Path badBool = tempDir.resolve("bad-bool.properties");
    Files.writeString(badBool, "includeOptIn = maybe\n");
    CliConfigFile loaded = CliConfigFile.load(badBool);
    assertThatThrownBy(() -> loaded.booleanValue("includeOptIn", false))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("Invalid boolean");

    Path badInt = tempDir.resolve("bad-int.properties");
    Files.writeString(badInt, "maxFindingsPerRule = abc\n");
    CliConfigFile loadedInt = CliConfigFile.load(badInt);
    assertThatThrownBy(() -> loadedInt.intValue("maxFindingsPerRule", 100))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("Invalid integer");
  }

  @Test
  void cliMergesConfigDefaultsAndAppliesCliFlagOverrides() throws IOException {
    Path config = tempDir.resolve("scan.properties");
    Files.writeString(
        config,
        """
        classes = %s
        jdbcUrl = jdbc:postgresql://127.0.0.1:1/unreachable
        user = rowguard_ro
        passwordEnv = DB_PW
        failOn = warning
        """
            .formatted(tempDir));

    // Config supplies classes/jdbcUrl/user; explicit CLI --fail-on bogus overrides config -> exit 2
    StringWriter out = new StringWriter();
    StringWriter err = new StringWriter();
    int invalidOverrideExit =
        RowGuardCli.execute(
            new String[] {"scan", "--config", config.toString(), "--fail-on", "bogus"},
            Map.of("DB_PW", "secret")::get,
            new PrintWriter(out),
            new PrintWriter(err));
    assertThat(invalidOverrideExit).isEqualTo(2);
    assertThat(err.toString()).contains("Invalid --fail-on");

    // Valid config passes usage validation and reaches DB connect -> exit 3 (unreachable port)
    StringWriter out2 = new StringWriter();
    StringWriter err2 = new StringWriter();
    int runtimeExit =
        RowGuardCli.execute(
            new String[] {"scan", "--config", config.toString()},
            Map.of("DB_PW", "secret")::get,
            new PrintWriter(out2),
            new PrintWriter(err2));
    assertThat(runtimeExit).isEqualTo(3);
    assertThat(err2.toString()).doesNotContain("secret");
  }
}
