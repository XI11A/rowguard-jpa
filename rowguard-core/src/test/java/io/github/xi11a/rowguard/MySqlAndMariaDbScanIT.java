package io.github.xi11a.rowguard;

import static org.assertj.core.api.Assertions.assertThat;

import com.mysql.cj.jdbc.MysqlDataSource;
import io.github.xi11a.rowguard.model.Finding;
import io.github.xi11a.rowguard.model.ScanResult;
import io.github.xi11a.rowguard.rule.Rules;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import javax.sql.DataSource;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.junit.jupiter.api.Test;
import org.mariadb.jdbc.MariaDbDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mariadb.MariaDBContainer;
import org.testcontainers.mysql.MySQLContainer;

@Testcontainers
class MySqlAndMariaDbScanIT {

  enum Status {
    ACTIVE,
    INACTIVE
  }

  enum Tier {
    FREE,
    PRO
  }

  @Entity
  @Table(name = "departments")
  static class DepartmentEntity {
    @Id long id;
    String code;
  }

  @Entity
  @Table(name = "employees")
  static class EmployeeEntity {
    @Id long id;

    @Enumerated(EnumType.STRING)
    Status status;

    @Enumerated(EnumType.ORDINAL)
    Tier tier;

    int grade;

    @Column(nullable = false)
    String email;

    @Column(length = 8)
    String shortCode;

    int badgeNumber;

    UUID externalId;

    LocalDate hiredOn;

    @JdbcTypeCode(SqlTypes.JSON)
    Map<String, Object> metadata;

    @ManyToOne
    @JoinColumn(name = "department_id")
    DepartmentEntity department;

    LocalDateTime updatedAt;
  }

  @Container
  static final MySQLContainer MYSQL =
      new MySQLContainer("mysql:8.4")
          .withDatabaseName("rowguard_mysql")
          .withUsername("rg_user")
          .withPassword("rg_pass");

  @Container
  static final MariaDBContainer MARIADB =
      new MariaDBContainer("mariadb:11.4")
          .withDatabaseName("rowguard_mariadb")
          .withUsername("rg_user")
          .withPassword("rg_pass");

  @Test
  void scansMySql8AndDetectsAllRulesAndWatermark() throws Exception {
    MysqlDataSource ds = new MysqlDataSource();
    ds.setURL(MYSQL.getJdbcUrl());
    ds.setUser(MYSQL.getUsername());
    ds.setPassword(MYSQL.getPassword());

    seedDatabase(ds, true);

    ScanResult full =
        RowGuard.builder()
            .entityClasses(List.of(DepartmentEntity.class, EmployeeEntity.class))
            .dataSource(ds)
            .rules(Rules.all())
            .build()
            .scan();

    assertThat(full.meta().databaseProduct()).containsIgnoringCase("MySQL");
    assertThat(full.meta().schema()).isEqualTo("rowguard_mysql");
    assertThat(full.notices()).isEmpty();

    Map<String, Long> countsByRule =
        full.findings().stream()
            .collect(Collectors.groupingBy(Finding::ruleId, Collectors.counting()));
    assertThat(countsByRule)
        .containsEntry("RG001", 2L) // 'LEGACY' + lowercase 'active'
        .containsEntry("RG002", 1L) // 9
        .containsEntry("RG003", 1L) // NULL grade
        .containsEntry("RG004", 1L) // NULL email
        .containsEntry("RG005", 1L) // 'TOO-LONG-CODE'
        .containsEntry("RG006", 1L) // 9999999999L
        .containsEntry("RG007", 1L) // 'not-a-uuid'
        .containsEntry("RG008", 2L) // 'bad-date' + '2026-02-30'
        .containsEntry("RG009", 2L) // 'not-json' + '[1,2]' (array when expecting object)
        .containsEntry("RG010", 1L); // department_id = 999

    ScanResult incremental =
        RowGuard.builder()
            .entityClasses(List.of(DepartmentEntity.class, EmployeeEntity.class))
            .dataSource(ds)
            .rules(Rules.all())
            .changedSince(Instant.parse("2026-12-01T00:00:00Z"))
            .watermarkColumn("updated_at")
            .build()
            .scan();

    assertThat(incremental.findings()).extracting(Finding::ruleId).containsExactly("RG010");
  }

  @Test
  void scansMariaDb11AndDetectsAllRulesAndWatermark() throws Exception {
    MariaDbDataSource ds = new MariaDbDataSource();
    ds.setUrl(MARIADB.getJdbcUrl());
    ds.setUser(MARIADB.getUsername());
    ds.setPassword(MARIADB.getPassword());

    seedDatabase(ds, false);

    ScanResult full =
        RowGuard.builder()
            .entityClasses(List.of(DepartmentEntity.class, EmployeeEntity.class))
            .dataSource(ds)
            .rules(Rules.all())
            .build()
            .scan();

    assertThat(full.meta().databaseProduct()).containsIgnoringCase("MariaDB");
    assertThat(full.meta().schema()).isEqualTo("rowguard_mariadb");
    assertThat(full.notices()).isEmpty();

    Map<String, Long> countsByRule =
        full.findings().stream()
            .collect(Collectors.groupingBy(Finding::ruleId, Collectors.counting()));
    assertThat(countsByRule)
        .containsEntry("RG001", 2L)
        .containsEntry("RG002", 1L)
        .containsEntry("RG003", 1L)
        .containsEntry("RG004", 1L)
        .containsEntry("RG005", 1L)
        .containsEntry("RG006", 1L)
        .containsEntry("RG007", 1L)
        .containsEntry("RG008", 2L)
        .containsEntry("RG009", 2L)
        .containsEntry("RG010", 1L);

    ScanResult incremental =
        RowGuard.builder()
            .entityClasses(List.of(DepartmentEntity.class, EmployeeEntity.class))
            .dataSource(ds)
            .rules(Rules.all())
            .changedSince(Instant.parse("2026-12-01T00:00:00Z"))
            .watermarkColumn("updated_at")
            .build()
            .scan();

    assertThat(incremental.findings()).extracting(Finding::ruleId).containsExactly("RG010");
  }

  private static void seedDatabase(DataSource ds, boolean nativeJsonCol) throws Exception {
    String jsonColType = nativeJsonCol ? "JSON" : "LONGTEXT";
    try (Connection conn = ds.getConnection();
        Statement stmt = conn.createStatement()) {
      stmt.execute("DROP TABLE IF EXISTS employees");
      stmt.execute("DROP TABLE IF EXISTS departments");
      stmt.execute("CREATE TABLE departments (id BIGINT PRIMARY KEY, code VARCHAR(32) NOT NULL)");
      stmt.execute(
          "CREATE TABLE employees ("
              + "id BIGINT PRIMARY KEY, "
              + "status VARCHAR(20), "
              + "tier INT, "
              + "grade INT, "
              + "email VARCHAR(100), "
              + "short_code VARCHAR(32), "
              + "badge_number BIGINT, "
              + "external_id VARCHAR(40), "
              + "hired_on VARCHAR(30), "
              + "metadata "
              + jsonColType
              + ", "
              + "department_id BIGINT, "
              + "updated_at DATETIME NOT NULL)");

      stmt.execute("INSERT INTO departments (id, code) VALUES (1, 'ENG')");
      // Clean row
      stmt.execute(
          "INSERT INTO employees VALUES (1, 'ACTIVE', 0, 5, 'ok@example.com', 'OK-1', 100, "
              + "'550e8400-e29b-41d4-a716-446655440000', '2026-01-15', '{\"role\":\"eng\"}', 1, "
              + "'2026-06-01 00:00:00')");
      // RG001 (unknown + lowercase case mismatch)
      stmt.execute(
          "INSERT INTO employees VALUES (2, 'LEGACY', 1, 5, 'a@b.com', 'OK', 1, "
              + "'550e8400-e29b-41d4-a716-446655440001', '2026-01-15', '{}', 1, '2026-06-01 00:00:00')");
      stmt.execute(
          "INSERT INTO employees VALUES (3, 'active', 1, 5, 'b@b.com', 'OK', 1, "
              + "'550e8400-e29b-41d4-a716-446655440002', '2026-01-15', '{}', 1, '2026-06-01 00:00:00')");
      // RG002 + RG003 + RG004
      stmt.execute(
          "INSERT INTO employees VALUES (4, 'ACTIVE', 9, NULL, NULL, 'OK', 1, "
              + "'550e8400-e29b-41d4-a716-446655440003', '2026-01-15', '{}', 1, '2026-06-01 00:00:00')");
      // RG005 + RG006 + RG007
      stmt.execute(
          "INSERT INTO employees VALUES (5, 'INACTIVE', 0, 5, 'c@b.com', 'TOO-LONG-CODE', 9999999999, "
              + "'not-a-uuid', '2026-01-15', '{}', 1, '2026-06-01 00:00:00')");
      // RG008 invalid strings (unparseable + invalid calendar date Feb 30)
      stmt.execute(
          "INSERT INTO employees VALUES (6, 'INACTIVE', 0, 5, 'd@b.com', 'OK', 1, "
              + "'550e8400-e29b-41d4-a716-446655440004', 'bad-date', '{}', 1, '2026-06-01 00:00:00')");
      stmt.execute(
          "INSERT INTO employees VALUES (7, 'INACTIVE', 0, 5, 'e@b.com', 'OK', 1, "
              + "'550e8400-e29b-41d4-a716-446655440005', '2026-02-30', '{}', 1, '2026-06-01 00:00:00')");
      // RG009 invalid JSON / wrong shape (for JSON column on MySQL 8.4 use LONGTEXT-safe valid JSON
      // '[1,2]' on row 9)
      if (!nativeJsonCol) {
        stmt.execute(
            "INSERT INTO employees VALUES (8, 'ACTIVE', 0, 5, 'f@b.com', 'OK', 1, "
                + "'550e8400-e29b-41d4-a716-446655440006', '2026-01-15', 'not-json', 1, '2026-06-01 00:00:00')");
      } else {
        stmt.execute(
            "INSERT INTO employees VALUES (8, 'ACTIVE', 0, 5, 'f@b.com', 'OK', 1, "
                + "'550e8400-e29b-41d4-a716-446655440006', '2026-01-15', '\"scalar\"', 1, '2026-06-01 00:00:00')");
      }
      stmt.execute(
          "INSERT INTO employees VALUES (9, 'ACTIVE', 0, 5, 'g@b.com', 'OK', 1, "
              + "'550e8400-e29b-41d4-a716-446655440007', '2026-01-15', '[1, 2]', 1, '2026-06-01 00:00:00')");
      // RG010 (orphan FK) placed after watermark cutoff for incremental check
      stmt.execute(
          "INSERT INTO employees VALUES (10, 'ACTIVE', 0, 5, 'h@b.com', 'OK', 1, "
              + "'550e8400-e29b-41d4-a716-446655440008', '2026-01-15', '{}', 999, '2026-12-10 00:00:00')");
    }
  }
}
