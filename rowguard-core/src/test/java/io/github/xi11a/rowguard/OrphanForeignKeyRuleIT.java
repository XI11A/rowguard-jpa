package io.github.xi11a.rowguard;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.xi11a.rowguard.model.ColumnSummary;
import io.github.xi11a.rowguard.model.Finding;
import io.github.xi11a.rowguard.model.Notice;
import io.github.xi11a.rowguard.model.ScanResult;
import io.github.xi11a.rowguard.rule.Rules;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
class OrphanForeignKeyRuleIT {

  @Entity
  @Table(name = "org_units")
  public static class OrgUnit {
    @Id public long id;

    @Column(name = "unit_code")
    public String unitCode;
  }

  @Entity
  @Table(name = "badge_profiles")
  public static class BadgeProfile {
    @Id public long id;
    public String label;
  }

  @Entity
  @Table(name = "staff_members")
  public static class StaffMember {
    @Id public long id;

    @ManyToOne
    @JoinColumn(name = "org_unit_id")
    public OrgUnit orgUnit;

    @ManyToOne
    @JoinColumn(name = "manager_id")
    public StaffMember manager;

    @OneToOne
    @JoinColumn(name = "badge_id")
    public BadgeProfile badge;

    @ManyToOne
    @JoinColumn(name = "unit_code", referencedColumnName = "unit_code")
    public OrgUnit unitByCode;
  }

  @Entity
  @Table(name = "missing_parent_entity")
  public static class MissingParent {
    @Id public long id;
  }

  @Entity
  @Table(name = "uuid_parent")
  public static class UuidParent {
    @Id public UUID id;
  }

  @Entity
  @Table(name = "notice_edge_child")
  public static class NoticeEdgeChild {
    @Id public long id;

    @ManyToOne
    @JoinColumn(name = "missing_parent_id")
    public MissingParent missingParent;

    @ManyToOne
    @JoinColumn(name = "uuid_parent_id")
    public UuidParent uuidParent;
  }

  @Container
  static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer("postgres:16-alpine")
          .withDatabaseName("rg_m11")
          .withUsername("postgres")
          .withPassword("postgres");

  @BeforeAll
  static void seedSchema() throws SQLException {
    try (Connection conn =
            DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        Statement stmt = conn.createStatement()) {
      stmt.execute(
          """
          CREATE TABLE org_units (
              id BIGINT PRIMARY KEY,
              unit_code VARCHAR(32) UNIQUE
          );
          INSERT INTO org_units (id, unit_code) VALUES (10, 'ENG'), (20, 'HR');

          CREATE TABLE badge_profiles (
              id BIGINT PRIMARY KEY,
              label VARCHAR(64)
          );
          INSERT INTO badge_profiles (id, label) VALUES (100, 'Standard');

          CREATE TABLE staff_members (
              id BIGINT PRIMARY KEY,
              org_unit_id BIGINT,
              manager_id BIGINT,
              badge_id BIGINT,
              unit_code VARCHAR(32)
          );
          INSERT INTO staff_members (id, org_unit_id, manager_id, badge_id, unit_code) VALUES
              (1, 10, NULL, 100, 'ENG'),
              (2, 999, 1, NULL, 'HR'),
              (3, 20, 888, 777, 'MISSING_CODE'),
              (4, NULL, 999, 100, NULL);

          CREATE TABLE uuid_parent (
              id UUID PRIMARY KEY
          );

          CREATE TABLE notice_edge_child (
              id BIGINT PRIMARY KEY,
              missing_parent_id BIGINT,
              uuid_parent_id VARCHAR(64)
          );
          INSERT INTO notice_edge_child (id, missing_parent_id, uuid_parent_id) VALUES
              (1, 42, '00000000-0000-0000-0000-000000000001');

          CREATE ROLE rg_m11_ro LOGIN PASSWORD 'rg_m11_ro';
          GRANT USAGE ON SCHEMA public TO rg_m11_ro;
          GRANT SELECT ON org_units, badge_profiles, staff_members, uuid_parent, notice_edge_child TO rg_m11_ro;
          """);
    }
  }

  @Test
  void rg010IsOptInAndDetectsOrphanManyToOneOneToOneSelfRefAndReferencedColumn() {
    ScanResult defaultScan =
        RowGuard.builder()
            .entityClasses(List.of(OrgUnit.class, BadgeProfile.class, StaffMember.class))
            .dataSource(readOnlyDataSource())
            .build()
            .scan();
    assertThat(defaultScan.meta().rulesEnabled()).doesNotContain("RG010");
    assertThat(defaultScan.findings()).isEmpty();

    ScanResult optInScan =
        RowGuard.builder()
            .entityClasses(List.of(OrgUnit.class, BadgeProfile.class, StaffMember.class))
            .dataSource(readOnlyDataSource())
            .includeOptInRules(true)
            .build()
            .scan();
    assertThat(optInScan.meta().rulesEnabled()).contains("RG010");

    Map<String, Long> counts =
        optInScan.summaries().stream()
            .collect(
                Collectors.toMap(s -> s.ruleId() + ":" + s.column(), ColumnSummary::totalBadRows));
    assertThat(counts)
        .containsExactlyInAnyOrderEntriesOf(
            Map.of(
                "RG010:org_unit_id", 1L,
                "RG010:manager_id", 2L,
                "RG010:badge_id", 1L,
                "RG010:unit_code", 1L));

    List<Finding> managerOrphans =
        optInScan.findings().stream()
            .filter(f -> "RG010".equals(f.ruleId()) && "manager_id".equals(f.column()))
            .toList();
    assertThat(managerOrphans)
        .extracting(Finding::observedValue)
        .containsExactlyInAnyOrder("888", "999");
  }

  @Test
  void emitsNoticesForMissingTargetTableAndTypeMismatchAndSupportsRedaction() {
    ScanResult noticeScan =
        RowGuard.builder()
            .entityClasses(List.of(MissingParent.class, UuidParent.class, NoticeEdgeChild.class))
            .dataSource(readOnlyDataSource())
            .rules(Rules.byIds(List.of("RG010")))
            .build()
            .scan();

    assertThat(noticeScan.findings()).isEmpty();
    assertThat(noticeScan.notices())
        .extracting(Notice::code)
        .contains("MISSING_TARGET_TABLE", "TYPE_MISMATCH");

    ScanResult redactedScan =
        RowGuard.builder()
            .entityClasses(List.of(OrgUnit.class, BadgeProfile.class, StaffMember.class))
            .dataSource(readOnlyDataSource())
            .rules(Rules.byIds(List.of("RG010")))
            .redactValues(true)
            .build()
            .scan();

    assertThat(redactedScan.findings())
        .hasSize(5)
        .allSatisfy(f -> {
          assertThat(f.observedValue()).isEqualTo("«redacted»");
          assertThat(f.message())
              .doesNotContain("999")
              .doesNotContain("888")
              .doesNotContain("777")
              .doesNotContain("MISSING_CODE");
        });
  }

  private static PGSimpleDataSource readOnlyDataSource() {
    PGSimpleDataSource ds = new PGSimpleDataSource();
    ds.setUrl(POSTGRES.getJdbcUrl());
    ds.setUser("rg_m11_ro");
    ds.setPassword("rg_m11_ro");
    return ds;
  }
}
