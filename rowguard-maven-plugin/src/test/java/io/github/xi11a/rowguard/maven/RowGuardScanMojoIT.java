package io.github.xi11a.rowguard.maven;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.apache.maven.model.Build;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.project.MavenProject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mariadb.MariaDBContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

@Testcontainers
class RowGuardScanMojoIT {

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
  static final MariaDBContainer MARIADB =
      new MariaDBContainer("mariadb:11.4")
          .withDatabaseName("rowguard_demo")
          .withUsername("rowguard_admin")
          .withPassword("rowguard_admin")
          .withCopyFileToContainer(
              MountableFile.forHostPath(resolveRepoPath("rowguard-demo/seed-mysql.sql")),
              "/docker-entrypoint-initdb.d/01-seed.sql");

  @TempDir Path tempDir;

  @Test
  void executesVerifyScanGeneratesReportsAndEnforcesFailOnThreshold() throws Exception {
    Path demoClasses = resolveRepoPath("rowguard-demo/target/classes");
    Path jsonOut = tempDir.resolve("target/rowguard.json");
    Path htmlOut = tempDir.resolve("target/rowguard.html");

    MavenProject project = new MavenProject();
    Build build = new Build();
    build.setOutputDirectory(demoClasses.toString());
    project.setBuild(build);

    RowGuardScanMojo failingMojo = new RowGuardScanMojo(Map.of("RG_RO_PW", "rowguard_ro")::get);
    failingMojo.project = project;
    failingMojo.jdbcUrl = POSTGRES.getJdbcUrl();
    failingMojo.user = "rowguard_ro";
    failingMojo.passwordEnv = "RG_RO_PW";
    failingMojo.jsonReport = jsonOut.toFile();
    failingMojo.htmlReport = htmlOut.toFile();
    failingMojo.failOn = "error";

    assertThatThrownBy(failingMojo::execute)
        .isInstanceOf(MojoFailureException.class)
        .hasMessageContaining("18 bad row(s)");

    assertThat(Files.readString(jsonOut)).contains("\"RG001\"").contains("\"totalBadRows\" : 4");
    assertThat(Files.readString(htmlOut))
        .contains("rowguard-jpa Scan Report")
        .contains("<script id=\"rowguard-data\" type=\"application/json\">");

    RowGuardScanMojo nonFailingMojo = new RowGuardScanMojo(Map.of("RG_RO_PW", "rowguard_ro")::get);
    nonFailingMojo.project = project;
    nonFailingMojo.jdbcUrl = POSTGRES.getJdbcUrl();
    nonFailingMojo.user = "rowguard_ro";
    nonFailingMojo.passwordEnv = "RG_RO_PW";
    nonFailingMojo.excludeTables = List.of("employees", "leave_requests");
    nonFailingMojo.failOn = "error";
    nonFailingMojo.execute();
  }

  @Test
  void executesVerifyScanAgainstMariaDbDemo() throws Exception {
    Path demoClasses = resolveRepoPath("rowguard-demo/target/classes");
    Path jsonOut = tempDir.resolve("target/mariadb-rowguard.json");

    MavenProject project = new MavenProject();
    Build build = new Build();
    build.setOutputDirectory(demoClasses.toString());
    project.setBuild(build);

    RowGuardScanMojo mojo = new RowGuardScanMojo(Map.of("RG_RO_PW", "rowguard_ro")::get);
    mojo.project = project;
    mojo.jdbcUrl = MARIADB.getJdbcUrl();
    mojo.user = "rowguard_ro";
    mojo.passwordEnv = "RG_RO_PW";
    mojo.jsonReport = jsonOut.toFile();
    mojo.failOn = "error";

    assertThatThrownBy(mojo::execute)
        .isInstanceOf(MojoFailureException.class)
        .hasMessageContaining("18 bad row(s)");

    assertThat(Files.readString(jsonOut))
        .contains("\"databaseProduct\" : \"MariaDB\"")
        .contains("\"schema\" : \"rowguard_demo\"")
        .contains("\"ruleId\" : \"RG001\"");
  }

  private static Path resolveRepoPath(String relativePath) {
    Path repoRoot =
        Files.isDirectory(Path.of("../rowguard-demo"))
            ? Path.of("..").toAbsolutePath().normalize()
            : Path.of(".").toAbsolutePath().normalize();
    return repoRoot.resolve(relativePath).normalize();
  }
}
