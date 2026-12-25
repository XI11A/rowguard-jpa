package io.github.xi11a.rowguard;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.xi11a.rowguard.model.ColumnSummary;
import io.github.xi11a.rowguard.model.Finding;
import io.github.xi11a.rowguard.model.Notice;
import io.github.xi11a.rowguard.model.ScanResult;
import io.github.xi11a.rowguard.rule.Rules;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
class TemporalAndJsonRulesIT {

  @Entity
  @Table(name = "temporal_json_items")
  public static class TemporalJsonItem {
    @Id public long id;
    public LocalDate legacyDate;
    public Instant legacyInstant;
    public LocalTime legacyTime;
    public LocalDate nativeDate;

    @JdbcTypeCode(SqlTypes.JSON)
    public Map<String, Object> objectPayload;

    @JdbcTypeCode(SqlTypes.JSON)
    public List<String> arrayTags;

    @JdbcTypeCode(SqlTypes.JSON)
    public String anyJsonText;
  }

  @Entity
  @Table(name = "numeric_mismatch_items")
  public static class NumericMismatchItem {
    @Id public long id;
    public LocalDate numericDate;
  }

  @Container
  static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer("postgres:16-alpine")
          .withDatabaseName("rg_m10")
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
          CREATE TABLE temporal_json_items (
              id BIGSERIAL PRIMARY KEY,
              legacy_date VARCHAR(32),
              legacy_instant VARCHAR(64),
              legacy_time VARCHAR(32),
              native_date DATE,
              object_payload JSONB,
              array_tags TEXT,
              any_json_text TEXT
          );
          INSERT INTO temporal_json_items (
              id, legacy_date, legacy_instant, legacy_time, native_date,
              object_payload, array_tags, any_json_text
          ) VALUES
              (1, '2026-12-25', '2026-12-25T10:15:30Z', '10:15:30', DATE '2026-12-25',
               '{"ok": true}'::jsonb, '["a", "b"]', '{"hello": "world"}'),
              (2, '2026-02-30', 'TBD', '25:99:00', DATE '2026-12-24',
               '[1, 2, 3]'::jsonb, '{"not": "array"}', '{broken-json'),
              (3, 'not-a-date', NULL, NULL, NULL,
               NULL, '{not-json', '["valid", "array"]'),
              (4, NULL, '2026-12-25 10:15:30+00', '08:00:00', DATE '2026-01-01',
               '{"x": 1}'::jsonb, '[]', NULL);

          CREATE TABLE numeric_mismatch_items (
              id BIGSERIAL PRIMARY KEY,
              numeric_date BIGINT
          );
          INSERT INTO numeric_mismatch_items (id, numeric_date) VALUES (1, 20261225);

          CREATE ROLE rg_m10_ro LOGIN PASSWORD 'rg_m10_ro';
          GRANT USAGE ON SCHEMA public TO rg_m10_ro;
          GRANT SELECT ON temporal_json_items, numeric_mismatch_items TO rg_m10_ro;
          """);
    }
  }

  @Test
  void detectsInvalidTemporalAndJsonShapeRowsAndTypeMismatch() {
    ScanResult result =
        RowGuard.builder()
            .entityClasses(List.of(TemporalJsonItem.class, NumericMismatchItem.class))
            .dataSource(readOnlyDataSource())
            .rules(Rules.byIds(List.of("RG008", "RG009")))
            .build()
            .scan();

    Map<String, Long> counts =
        result.summaries().stream()
            .collect(
                Collectors.toMap(s -> s.ruleId() + ":" + s.column(), ColumnSummary::totalBadRows));

    assertThat(counts)
        .containsExactlyInAnyOrderEntriesOf(
            Map.of(
                "RG008:legacy_date", 2L,
                "RG008:legacy_instant", 1L,
                "RG008:legacy_time", 1L,
                "RG009:object_payload", 1L,
                "RG009:array_tags", 2L,
                "RG009:any_json_text", 1L));

    assertThat(result.notices()).extracting(Notice::code).contains("TYPE_MISMATCH");

    List<Finding> dateFindings =
        result.findings().stream()
            .filter(f -> "RG008".equals(f.ruleId()) && "legacy_date".equals(f.column()))
            .toList();
    assertThat(dateFindings)
        .extracting(Finding::observedValue)
        .containsExactlyInAnyOrder("2026-02-30", "not-a-date");
  }

  @Test
  void redactsObservedValuesForRg008AndRg009() {
    ScanResult result =
        RowGuard.builder()
            .entityClasses(List.of(TemporalJsonItem.class))
            .dataSource(readOnlyDataSource())
            .rules(Rules.byIds(List.of("RG008", "RG009")))
            .redactValues(true)
            .build()
            .scan();

    assertThat(result.findings())
        .hasSize(8)
        .allSatisfy(f -> {
          assertThat(f.rowId()).containsKey("id");
          assertThat(f.observedValue()).isEqualTo("«redacted»");
          assertThat(f.message())
              .doesNotContain("2026-02-30")
              .doesNotContain("{broken-json")
              .doesNotContain("TBD");
        });
  }

  private static PGSimpleDataSource readOnlyDataSource() {
    PGSimpleDataSource ds = new PGSimpleDataSource();
    ds.setUrl(POSTGRES.getJdbcUrl());
    ds.setUser("rg_m10_ro");
    ds.setPassword("rg_m10_ro");
    return ds;
  }
}
