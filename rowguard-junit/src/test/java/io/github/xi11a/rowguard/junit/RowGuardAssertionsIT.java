package io.github.xi11a.rowguard.junit;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.xi11a.rowguard.model.Severity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Persistence;
import jakarta.persistence.Table;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.opentest4j.AssertionFailedError;
import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

@Testcontainers
class RowGuardAssertionsIT {

  enum Status {
    ACTIVE,
    ON_LEAVE,
    TERMINATED
  }

  enum LeaveType {
    ANNUAL,
    SICK,
    UNPAID
  }

  @Entity
  @Table(name = "departments")
  static class DepartmentRecord {
    @Id long id;
    String code;
    String name;
  }

  @Entity
  @Table(name = "employees")
  static class EmployeeRecord {
    @Id long id;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    Status status;

    int grade;

    @Column(length = 200)
    String bio;
  }

  @Entity
  @Table(name = "leave_requests")
  static class LeaveRequestRecord {
    @Id long id;

    @Enumerated(EnumType.ORDINAL)
    LeaveType type;

    boolean approved;

    @Column(nullable = false)
    String reason;
  }

  @Container
  static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer("postgres:16-alpine")
          .withDatabaseName("rowguard_demo")
          .withUsername("rowguard_admin")
          .withPassword("rowguard_admin")
          .withCopyFileToContainer(
              MountableFile.forHostPath(resolveDemoSeedSql()),
              "/docker-entrypoint-initdb.d/01-seed.sql");

  @Test
  void assertsBadRowsWithEntityManagerFactoryAndPassesWhenCleanTablesExcluded() {
    PGSimpleDataSource dataSource = readOnlyDataSource();
    Map<String, Object> props =
        Map.of(
            "jakarta.persistence.nonJtaDataSource",
            dataSource,
            "hibernate.hbm2ddl.auto",
            "none",
            "hibernate.boot.allow_jdbc_metadata_access",
            "false",
            "hibernate.dialect",
            "org.hibernate.dialect.PostgreSQLDialect");

    try (EntityManagerFactory emf =
        Persistence.createEntityManagerFactory("rowguard-junit-it", props)) {
      assertThatThrownBy(() -> RowGuardAssertions.assertNoBadRows(emf, dataSource))
          .isInstanceOf(AssertionFailedError.class)
          .hasMessageContaining("RG001")
          .hasMessageContaining("RG002")
          .hasMessageContaining("RG003")
          .hasMessageContaining("RG004")
          .hasMessageContaining("RG005")
          .hasMessageContaining("FAIL: 18 bad row(s)");

      assertThatCode(() ->
              RowGuardAssertions.assertNoBadRows(
                  emf,
                  dataSource,
                  Severity.ERROR,
                  builder -> builder.excludeTable("employees").excludeTable("leave_requests")))
          .doesNotThrowAnyException();

      assertThatThrownBy(() -> RowGuardAssertions.assertNoBadRows(emf, dataSource, true))
          .isInstanceOf(AssertionFailedError.class)
          .hasMessageContaining("RG001");

      // Future changedSince with a missing watermark column skips safely via notice (0 bad rows)
      assertThatCode(() ->
              RowGuardAssertions.assertNoBadRows(
                  emf,
                  dataSource,
                  java.time.Instant.parse("2099-01-01T00:00:00Z"),
                  "nonexistent_watermark_col"))
          .doesNotThrowAnyException();
    }
  }

  private static PGSimpleDataSource readOnlyDataSource() {
    PGSimpleDataSource ds = new PGSimpleDataSource();
    ds.setUrl(POSTGRES.getJdbcUrl());
    ds.setUser("rowguard_ro");
    ds.setPassword("rowguard_ro");
    return ds;
  }

  private static Path resolveDemoSeedSql() {
    Path repoRoot =
        Files.isDirectory(Path.of("../rowguard-demo"))
            ? Path.of("..").toAbsolutePath().normalize()
            : Path.of(".").toAbsolutePath().normalize();
    return repoRoot.resolve("rowguard-demo/seed.sql").normalize();
  }
}
