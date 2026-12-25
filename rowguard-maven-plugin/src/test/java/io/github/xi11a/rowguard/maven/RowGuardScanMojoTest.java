package io.github.xi11a.rowguard.maven;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.maven.plugin.MojoExecutionException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RowGuardScanMojoTest {

  @TempDir Path tempDir;

  @Test
  void skipTrueReturnsWithoutConnectingOrValidating() throws Exception {
    RowGuardScanMojo mojo = new RowGuardScanMojo(Map.<String, String>of()::get);
    mojo.skip = true;
    mojo.execute();
  }

  @Test
  void invalidConfigurationThrowsMojoExecutionExceptionWithoutLeakingSecrets() {
    RowGuardScanMojo badUrl = new RowGuardScanMojo(Map.of("DB_PW", "top_secret")::get);
    badUrl.jdbcUrl = "jdbc:oracle:thin:@localhost:1521:xe";
    badUrl.user = "ro";
    badUrl.passwordEnv = "DB_PW";
    assertThatThrownBy(badUrl::execute)
        .isInstanceOf(MojoExecutionException.class)
        .hasMessageContaining("jdbc:postgresql:")
        .hasMessageNotContaining("top_secret");

    RowGuardScanMojo badFailOn = new RowGuardScanMojo(Map.of("DB_PW", "top_secret")::get);
    badFailOn.jdbcUrl = "jdbc:postgresql://localhost:5432/db";
    badFailOn.user = "ro";
    badFailOn.passwordEnv = "DB_PW";
    badFailOn.classesDirectories = List.of(tempDir.toFile());
    badFailOn.failOn = "critical";
    assertThatThrownBy(badFailOn::execute)
        .isInstanceOf(MojoExecutionException.class)
        .hasMessageContaining("Invalid failOn")
        .hasMessageNotContaining("top_secret");

    RowGuardScanMojo missingWatermark = new RowGuardScanMojo(Map.of("DB_PW", "top_secret")::get);
    missingWatermark.jdbcUrl = "jdbc:postgresql://localhost:5432/db";
    missingWatermark.user = "ro";
    missingWatermark.passwordEnv = "DB_PW";
    missingWatermark.classesDirectories = List.of(tempDir.toFile());
    missingWatermark.changedSince = "2026-12-01T00:00:00Z";
    assertThatThrownBy(missingWatermark::execute)
        .isInstanceOf(MojoExecutionException.class)
        .hasMessageContaining("watermarkColumn")
        .hasMessageNotContaining("top_secret");
  }

  @Test
  void credentialSupportResolvesSourcesAndMasksSecretsAndUrls() throws Exception {
    List<String> warnings = new ArrayList<>();
    assertThat(
            MavenCredentialSupport.resolvePassword(
                "RG_PW", null, null, Map.of("RG_PW", "env_pw")::get, warnings::add))
        .isEqualTo("env_pw");

    Path pwFile = tempDir.resolve("db.pass");
    Files.writeString(pwFile, "file_pw\n");
    assertThat(
            MavenCredentialSupport.resolvePassword(
                null, pwFile, null, Map.<String, String>of()::get, warnings::add))
        .isEqualTo("file_pw");

    assertThat(
            MavenCredentialSupport.resolvePassword(
                null, null, "inline_pw", Map.<String, String>of()::get, warnings::add))
        .isEqualTo("inline_pw");
    assertThat(warnings).singleElement().asString().contains("passwordEnv");

    assertThat(
            MavenCredentialSupport.sanitizeMessage(
                "Failed jdbc:postgresql://u:secret123@host/db?password=abc using secret123",
                "secret123"))
        .contains("u:[REDACTED]@host")
        .contains("password=[REDACTED]")
        .doesNotContain("secret123");
  }
}
