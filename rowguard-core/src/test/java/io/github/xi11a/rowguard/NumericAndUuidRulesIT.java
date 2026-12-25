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
class NumericAndUuidRulesIT {

  @Entity
  @Table(name = "numeric_uuid_items")
  public static class NumericUuidItem {
    @Id public long id;
    public short shortVal;
    public Integer intVal;
    public Long longVal;
    public float floatVal;
    public UUID textUuid;
    public UUID nativeUuid;
  }

  @Entity
  @Table(name = "type_mismatch_items")
  public static class TypeMismatchItem {
    @Id public long id;
    public int textBackedInt;
  }

  @Container
  static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer("postgres:16-alpine")
          .withDatabaseName("rg_m9")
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
          CREATE TABLE numeric_uuid_items (
              id BIGSERIAL PRIMARY KEY,
              short_val INTEGER NOT NULL,
              int_val BIGINT,
              long_val NUMERIC(30, 0),
              float_val DOUBLE PRECISION NOT NULL,
              text_uuid VARCHAR(64),
              native_uuid UUID
          );
          INSERT INTO numeric_uuid_items (id, short_val, int_val, long_val, float_val, text_uuid, native_uuid) VALUES
              (1, 12, 42, 100, 1.5, '550e8400-e29b-41d4-a716-446655440000', '550e8400-e29b-41d4-a716-446655440000'),
              (2, -32769, 3000000000, 99999999999999999999, 1e50, 'not-a-uuid', NULL),
              (3, 40000, -3000000000, -50, 'Infinity', '1234', '550E8400-E29B-41D4-A716-446655440001'),
              (4, 32767, NULL, NULL, -12.25, '550E8400-E29B-41D4-A716-446655440001', NULL);

          CREATE TABLE type_mismatch_items (
              id BIGSERIAL PRIMARY KEY,
              text_backed_int VARCHAR(32)
          );
          INSERT INTO type_mismatch_items (id, text_backed_int) VALUES (1, 'abc');

          CREATE ROLE rg_m9_ro LOGIN PASSWORD 'rg_m9_ro';
          GRANT USAGE ON SCHEMA public TO rg_m9_ro;
          GRANT SELECT ON numeric_uuid_items, type_mismatch_items TO rg_m9_ro;
          """);
    }
  }

  @Test
  void detectsNumericOverflowInvalidUuidAndTypeMismatchNotices() {
    ScanResult result =
        RowGuard.builder()
            .entityClasses(List.of(NumericUuidItem.class, TypeMismatchItem.class))
            .dataSource(readOnlyDataSource())
            .rules(Rules.byIds(List.of("RG006", "RG007")))
            .build()
            .scan();

    Map<String, Long> counts =
        result.summaries().stream()
            .collect(
                Collectors.toMap(s -> s.ruleId() + ":" + s.column(), ColumnSummary::totalBadRows));

    assertThat(counts)
        .containsExactlyInAnyOrderEntriesOf(
            Map.of(
                "RG006:short_val", 2L,
                "RG006:int_val", 2L,
                "RG006:long_val", 1L,
                "RG006:float_val", 2L,
                "RG007:text_uuid", 2L));

    assertThat(result.notices()).extracting(Notice::code).contains("TYPE_MISMATCH");

    List<Finding> uuidFindings =
        result.findings().stream().filter(f -> "RG007".equals(f.ruleId())).toList();
    assertThat(uuidFindings)
        .extracting(Finding::observedValue)
        .containsExactlyInAnyOrder("not-a-uuid", "1234");
  }

  @Test
  void redactsObservedValuesForRg006AndRg007() {
    ScanResult result =
        RowGuard.builder()
            .entityClasses(List.of(NumericUuidItem.class))
            .dataSource(readOnlyDataSource())
            .rules(Rules.byIds(List.of("RG006", "RG007")))
            .redactValues(true)
            .build()
            .scan();

    assertThat(result.findings())
        .hasSize(9)
        .allSatisfy(f -> {
          assertThat(f.rowId()).containsKey("id");
          assertThat(f.observedValue()).isEqualTo("«redacted»");
          assertThat(f.message()).doesNotContain("not-a-uuid").doesNotContain("3000000000");
        });
  }

  private static PGSimpleDataSource readOnlyDataSource() {
    PGSimpleDataSource ds = new PGSimpleDataSource();
    ds.setUrl(POSTGRES.getJdbcUrl());
    ds.setUser("rg_m9_ro");
    ds.setPassword("rg_m9_ro");
    return ds;
  }
}
