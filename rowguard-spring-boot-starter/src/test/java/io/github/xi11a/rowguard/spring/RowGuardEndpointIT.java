package io.github.xi11a.rowguard.spring;

import static org.assertj.core.api.Assertions.assertThat;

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
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
class RowGuardEndpointIT {

  public enum MemberStatus {
    ACTIVE,
    SUSPENDED
  }

  @Entity
  @Table(name = "sb_members")
  public static class Member {
    @Id public long id;

    @Enumerated(EnumType.STRING)
    public MemberStatus status;

    @Column(length = 8)
    public String code;

    public int points;
  }

  @SpringBootApplication
  static class TestSpringApp {}

  @Container
  static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer("postgres:16-alpine")
          .withDatabaseName("rg_m14")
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
          CREATE TABLE sb_members (
              id BIGINT PRIMARY KEY,
              status VARCHAR(32),
              code VARCHAR(32),
              points INTEGER
          );
          INSERT INTO sb_members (id, status, code, points) VALUES
              (1, 'ACTIVE', 'OK', 10),
              (2, 'ARCHIVED', 'TOO_LONG_CODE', NULL),
              (3, 'SUSPENDED', 'VALID', 20);

          CREATE ROLE rg_m14_ro LOGIN PASSWORD 'rg_m14_ro';
          GRANT USAGE ON SCHEMA public TO rg_m14_ro;
          GRANT SELECT ON sb_members TO rg_m14_ro;
          """);
    }
  }

  @Test
  void endpointScansSpringJpaMetamodelReadOnlyRedactsValuesAndCachesSnapshot() {
    try (ConfigurableApplicationContext ctx =
        new SpringApplicationBuilder(TestSpringApp.class)
            .web(WebApplicationType.NONE)
            .properties(
                "spring.datasource.url=" + POSTGRES.getJdbcUrl(),
                "spring.datasource.username=rg_m14_ro",
                "spring.datasource.password=rg_m14_ro",
                "spring.jpa.hibernate.ddl-auto=none",
                "management.endpoints.web.exposure.include=rowguard",
                "rowguard.cache-ttl=5m")
            .run()) {
      RowGuardEndpoint endpoint = ctx.getBean(RowGuardEndpoint.class);

      RowGuardEndpoint.RowGuardSnapshot first = endpoint.rowguard();
      assertThat(first.status()).isEqualTo("ERROR");
      assertThat(first.totalBadRows()).isEqualTo(3L);
      assertThat(first.meta().valuesRedacted()).isTrue();
      assertThat(first.findings())
          .hasSize(3)
          .anySatisfy(f -> {
            if ("RG001".equals(f.ruleId()) || "RG005".equals(f.ruleId())) {
              assertThat(f.observedValue()).isEqualTo("«redacted»");
            }
          });

      RowGuardEndpoint.RowGuardSnapshot second = endpoint.rowguard();
      assertThat(second.meta().startedAt()).isEqualTo(first.meta().startedAt());
    }
  }
}
