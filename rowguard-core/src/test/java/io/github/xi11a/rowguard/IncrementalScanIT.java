package io.github.xi11a.rowguard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.xi11a.rowguard.model.ColumnSummary;
import io.github.xi11a.rowguard.model.Finding;
import io.github.xi11a.rowguard.model.Notice;
import io.github.xi11a.rowguard.model.ScanResult;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
class IncrementalScanIT {

  public enum TicketState {
    OPEN,
    CLOSED
  }

  @Entity
  @Table(name = "inc_tickets")
  public static class Ticket {
    @Id public long id;

    @Enumerated(EnumType.STRING)
    public TicketState state;

    @Column(length = 10)
    public String code;

    public Instant updatedAt;
  }

  @Entity
  @Table(name = "inc_audit_logs")
  public static class AuditLog {
    @Id public long id;

    @Enumerated(EnumType.STRING)
    public TicketState state;

    public String loggedDay;
  }

  @Entity
  @Table(name = "inc_no_watermark")
  public static class StaticLookup {
    @Id public long id;

    @Enumerated(EnumType.STRING)
    public TicketState state;
  }

  @Container
  static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer("postgres:16-alpine")
          .withDatabaseName("rg_m12")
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
          CREATE TABLE inc_tickets (
              id BIGINT PRIMARY KEY,
              state VARCHAR(32),
              code VARCHAR(64),
              updated_at TIMESTAMPTZ NOT NULL
          );
          INSERT INTO inc_tickets (id, state, code, updated_at) VALUES
              (1, 'LEGACY_OLD', 'TOO_LONG_OLD_CODE', '2026-11-15T12:00:00Z'),
              (2, 'OPEN', 'OK', '2026-11-30T23:59:59Z'),
              (3, 'LEGACY_NEW', 'VALID', '2026-12-01T00:00:00Z'),
              (4, 'CLOSED', 'OVER_TEN_CHARS_NEW', '2026-12-10T08:30:00Z');

          CREATE TABLE inc_audit_logs (
              id BIGINT PRIMARY KEY,
              state VARCHAR(32),
              created_at TIMESTAMP NOT NULL,
              logged_day VARCHAR(32) NOT NULL
          );
          INSERT INTO inc_audit_logs (id, state, created_at, logged_day) VALUES
              (1, 'BAD_BEFORE', '2026-11-20 10:00:00', 'not-temporal'),
              (2, 'BAD_AFTER', '2026-12-05 10:00:00', 'not-temporal');

          CREATE TABLE inc_no_watermark (
              id BIGINT PRIMARY KEY,
              state VARCHAR(32)
          );
          INSERT INTO inc_no_watermark (id, state) VALUES (1, 'BAD_STATIC');

          CREATE ROLE rg_m12_ro LOGIN PASSWORD 'rg_m12_ro';
          GRANT USAGE ON SCHEMA public TO rg_m12_ro;
          GRANT SELECT ON inc_tickets, inc_audit_logs, inc_no_watermark TO rg_m12_ro;
          """);
    }
  }

  @Test
  void scansOnlyRowsAtOrAfterChangedSinceAndSupportsTableOverrides() {
    Instant cutoff = Instant.parse("2026-12-01T00:00:00Z");

    ScanResult result =
        RowGuard.builder()
            .entityClasses(List.of(Ticket.class, AuditLog.class))
            .dataSource(readOnlyDataSource())
            .changedSince(cutoff)
            .watermarkColumn("updated_at")
            .watermarkColumn("inc_audit_logs", "created_at")
            .build()
            .scan();

    Map<String, Long> counts =
        result.summaries().stream()
            .collect(
                Collectors.toMap(s -> s.table() + ":" + s.ruleId(), ColumnSummary::totalBadRows));
    assertThat(counts)
        .containsExactlyInAnyOrderEntriesOf(
            Map.of(
                "inc_tickets:RG001", 1L,
                "inc_tickets:RG005", 1L,
                "inc_audit_logs:RG001", 1L));

    assertThat(result.findings())
        .extracting(Finding::observedValue)
        .containsExactlyInAnyOrder("LEGACY_NEW", "OVER_TEN_CHARS_NEW", "BAD_AFTER");
  }

  @Test
  void emitsSkipNoticesForMissingOrNonTemporalWatermarkColumnAndRequiresColumnConfigured() {
    Instant cutoff = Instant.parse("2026-12-01T00:00:00Z");

    assertThatThrownBy(() ->
            RowGuard.builder()
                .entityClasses(List.of(Ticket.class))
                .dataSource(readOnlyDataSource())
                .changedSince(cutoff)
                .build())
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("watermarkColumn");

    ScanResult result =
        RowGuard.builder()
            .entityClasses(List.of(StaticLookup.class, AuditLog.class))
            .dataSource(readOnlyDataSource())
            .changedSince(cutoff)
            .watermarkColumn("updated_at")
            .watermarkColumn("inc_audit_logs", "logged_day")
            .build()
            .scan();

    assertThat(result.findings()).isEmpty();
    assertThat(result.notices())
        .extracting(Notice::code)
        .contains("MISSING_WATERMARK_COLUMN", "INVALID_WATERMARK_COLUMN");
  }

  private static PGSimpleDataSource readOnlyDataSource() {
    PGSimpleDataSource ds = new PGSimpleDataSource();
    ds.setUrl(POSTGRES.getJdbcUrl());
    ds.setUser("rg_m12_ro");
    ds.setPassword("rg_m12_ro");
    return ds;
  }
}
