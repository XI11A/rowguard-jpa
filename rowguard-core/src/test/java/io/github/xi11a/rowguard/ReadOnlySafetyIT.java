package io.github.xi11a.rowguard;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.xi11a.rowguard.model.ColumnSummary;
import io.github.xi11a.rowguard.model.Finding;
import io.github.xi11a.rowguard.model.Notice;
import io.github.xi11a.rowguard.model.ScanResult;
import io.github.xi11a.rowguard.rule.Rules;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Converter;
import jakarta.persistence.DiscriminatorColumn;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import javax.sql.DataSource;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

@Testcontainers
class ReadOnlySafetyIT {

  private static final Set<String> ALLOWED_READ_ONLY_SESSION_SQL =
      Set.of("SET TRANSACTION READ ONLY");

  @Container
  static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer("postgres:16-alpine")
          .withDatabaseName("rowguard_demo")
          .withUsername("rowguard_admin")
          .withPassword("rowguard_admin")
          .withCopyFileToContainer(
              MountableFile.forHostPath(resolveDemoSeedSql()),
              "/docker-entrypoint-initdb.d/01-seed.sql");

  public enum SampleEnum {
    ALPHA,
    BETA
  }

  @Entity
  @Table(name = "employees")
  public static class MismatchedAndMissingEntity {
    @Id private Long id;

    // Mapped as STRING enum, but DB column 'grade' is INTEGER -> TYPE_MISMATCH notice
    @Enumerated(EnumType.STRING)
    private SampleEnum grade;

    // Does not exist in seed.sql -> MISSING_COLUMN notice
    private String nonexistentColumn;
  }

  @Entity
  @Table(name = "does_not_exist")
  public static class MissingTableEntity {
    @Id private Long id;
    private int count;
  }

  public static class YesNoConverter implements AttributeConverter<Boolean, String> {
    @Override
    public String convertToDatabaseColumn(Boolean attribute) {
      return Boolean.TRUE.equals(attribute) ? "Y" : "N";
    }

    @Override
    public Boolean convertToEntityAttribute(String dbData) {
      return "Y".equals(dbData);
    }
  }

  public record CustomCode(String value) {}

  @Converter(autoApply = true)
  public static class AutoCodeConverter implements AttributeConverter<CustomCode, String> {
    @Override
    public String convertToDatabaseColumn(CustomCode attribute) {
      return attribute == null ? null : attribute.value();
    }

    @Override
    public CustomCode convertToEntityAttribute(String dbData) {
      return dbData == null ? null : new CustomCode(dbData);
    }
  }

  @Entity
  @Table(name = "converter_edge_cases")
  public static class ConverterEdgeEntity {
    @Id private Long id;

    @Convert(converter = YesNoConverter.class)
    @Column(nullable = false)
    private Boolean activeFlag;

    private CustomCode autoCode;

    @Column(nullable = false)
    private String label;
  }

  @Entity
  @Table(name = "native_enum_cases")
  public static class NativeEnumEntity {
    @Id private Long id;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private SampleEnum state;
  }

  @Embeddable
  public static class CompositeKey implements Serializable {
    private static final long serialVersionUID = 1L;
    private String tenantId;
    private String itemCode;

    @Override
    public boolean equals(Object o) {
      if (this == o) {
        return true;
      }
      if (!(o instanceof CompositeKey other)) {
        return false;
      }
      return Objects.equals(tenantId, other.tenantId) && Objects.equals(itemCode, other.itemCode);
    }

    @Override
    public int hashCode() {
      return Objects.hash(tenantId, itemCode);
    }
  }

  @Entity
  @Table(name = "composite_id_cases")
  public static class CompositeIdEntity {
    @EmbeddedId private CompositeKey id;

    @Column(nullable = false)
    private String title;
  }

  @Entity
  @Table(name = "single_table_cases")
  @Inheritance(strategy = InheritanceType.SINGLE_TABLE)
  @DiscriminatorColumn(name = "kind")
  public abstract static class SingleTableBase {
    @Id private Long id;

    @Column(nullable = false)
    private String baseCode;
  }

  @Entity
  @DiscriminatorValue("SUB")
  public static class SingleTableSub extends SingleTableBase {
    @Column(nullable = false)
    private Double payloadTons;

    @Column(length = 5)
    private String subTag;
  }

  @Test
  void failsIfAnyExecutedQueryDoesNotStartWithSelectOrIfCommitIsCalled() {
    PGSimpleDataSource delegate = readOnlyDataSource();

    List<String> executedPreparedQueries = new ArrayList<>();
    DataSource spyingDataSource = selectOnlySpy(delegate, executedPreparedQueries);

    ScanResult result =
        RowGuard.builder()
            .scanPaths(List.of(resolveDemoClassesDir()))
            .dataSource(spyingDataSource)
            .schema("public")
            .rules(Rules.all())
            .build()
            .scan();

    assertThat(result.summaries()).isNotEmpty();
    assertThat(executedPreparedQueries)
        .isNotEmpty()
        .allSatisfy(
            sql -> assertThat(sql.stripLeading().toUpperCase(Locale.ROOT)).startsWith("SELECT "));
  }

  @Test
  void worksWhenPostgreSqlEnforcesDefaultTransactionReadOnlyOn() {
    PGSimpleDataSource dataSource = readOnlyDataSource();
    dataSource.setOptions("-c default_transaction_read_only=on");

    ScanResult result =
        RowGuard.builder()
            .scanPaths(List.of(resolveDemoClassesDir()))
            .dataSource(dataSource)
            .schema("public")
            .rules(Rules.all())
            .maxFindingsPerRule(2)
            .build()
            .scan();

    ColumnSummary statusSummary =
        result.summaries().stream()
            .filter(s -> "RG001".equals(s.ruleId()) && "status".equals(s.column()))
            .findFirst()
            .orElseThrow();

    assertThat(statusSummary.totalBadRows()).isEqualTo(4L);
    assertThat(statusSummary.sampledRows()).isEqualTo(2);
  }

  @Test
  void emitsSkipNoticesForTypeMismatchMissingColumnAndMissingTable() {
    PGSimpleDataSource dataSource = readOnlyDataSource();

    ScanResult result =
        RowGuard.builder()
            .entityClasses(List.of(MismatchedAndMissingEntity.class, MissingTableEntity.class))
            .dataSource(dataSource)
            .schema("public")
            .rules(Rules.all())
            .build()
            .scan();

    assertThat(result.notices())
        .extracting(Notice::code)
        .contains("TYPE_MISMATCH", "MISSING_COLUMN", "MISSING_TABLE");
  }

  @Test
  void handlesConvertersNativeEnumCompositeIdAndSingleTableSubclassInPostgres() throws Exception {
    try (Connection adminConn =
            DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        Statement stmt = adminConn.createStatement()) {
      stmt.execute(
          """
          DO $$
          BEGIN
            IF NOT EXISTS (SELECT 1 FROM pg_type WHERE typname = 'sample_enum_type') THEN
              CREATE TYPE sample_enum_type AS ENUM ('ALPHA', 'BETA', 'GAMMA');
            END IF;
          END $$;
          """);
      stmt.execute(
          """
          CREATE TABLE IF NOT EXISTS converter_edge_cases (
            id BIGINT PRIMARY KEY,
            active_flag VARCHAR(1),
            auto_code VARCHAR(20),
            label TEXT
          );
          TRUNCATE converter_edge_cases;
          INSERT INTO converter_edge_cases (id, active_flag, auto_code, label)
          VALUES (1, NULL, NULL, NULL), (2, 'Y', 'X', 'ok');
          """);
      stmt.execute(
          """
          CREATE TABLE IF NOT EXISTS native_enum_cases (
            id BIGINT PRIMARY KEY,
            state sample_enum_type
          );
          TRUNCATE native_enum_cases;
          INSERT INTO native_enum_cases (id, state) VALUES (1, 'ALPHA'), (2, 'GAMMA');
          """);
      stmt.execute(
          """
          CREATE TABLE IF NOT EXISTS composite_id_cases (
            tenant_id VARCHAR(32),
            item_code VARCHAR(32),
            title TEXT,
            PRIMARY KEY (tenant_id, item_code)
          );
          TRUNCATE composite_id_cases;
          INSERT INTO composite_id_cases (tenant_id, item_code, title)
          VALUES ('acme', 'A-1', 'Valid'), ('acme', 'A-2', NULL);
          """);
      stmt.execute(
          """
          CREATE TABLE IF NOT EXISTS single_table_cases (
            id BIGINT PRIMARY KEY,
            kind VARCHAR(16),
            base_code TEXT,
            payload_tons DOUBLE PRECISION,
            sub_tag TEXT
          );
          TRUNCATE single_table_cases;
          INSERT INTO single_table_cases (id, kind, base_code, payload_tons, sub_tag)
          VALUES (1, 'OTHER', 'OK', NULL, 'TOO_LONG_TAG');
          """);
      stmt.execute(
          "GRANT SELECT ON converter_edge_cases, native_enum_cases, composite_id_cases, single_table_cases TO rowguard_ro;");
    }

    ScanResult result =
        RowGuard.builder()
            .entityClasses(
                List.of(
                    ConverterEdgeEntity.class,
                    AutoCodeConverter.class,
                    NativeEnumEntity.class,
                    CompositeIdEntity.class,
                    CompositeKey.class,
                    SingleTableBase.class,
                    SingleTableSub.class))
            .dataSource(readOnlyDataSource())
            .schema("public")
            .rules(Rules.all())
            .build()
            .scan();

    // Converters emit 2 CUSTOM_CONVERTER skip notices (active_flag + auto_code) and are NOT flagged
    // by RG004
    long converterNotices =
        result.notices().stream().filter(n -> "CUSTOM_CONVERTER".equals(n.code())).count();
    assertThat(converterNotices).isEqualTo(2L);
    assertThat(result.findings())
        .noneMatch(f ->
            "converter_edge_cases".equals(f.table())
                && ("active_flag".equals(f.column()) || "auto_code".equals(f.column())));
    assertThat(result.findings())
        .anyMatch(f ->
            "converter_edge_cases".equals(f.table())
                && "label".equals(f.column())
                && "RG004".equals(f.ruleId()));

    // Native PG enum column uses ::text cast cleanly and detects 'GAMMA' not in [ALPHA, BETA]
    assertThat(result.findings())
        .anyMatch(f ->
            "native_enum_cases".equals(f.table())
                && "RG001".equals(f.ruleId())
                && "GAMMA".equals(f.observedValue()));

    // Composite ID returns multi-column rowId
    Finding compositeFinding =
        result.findings().stream()
            .filter(f -> "composite_id_cases".equals(f.table()))
            .findFirst()
            .orElseThrow();
    assertThat(compositeFinding.rowId())
        .containsExactlyInAnyOrderEntriesOf(Map.of("tenant_id", "acme", "item_code", "A-2"));

    // SINGLE_TABLE subclass nullable/primitive skipped by RG004, while RG005 checks sub_tag
    assertThat(result.findings())
        .noneMatch(
            f -> "single_table_cases".equals(f.table()) && "payload_tons".equals(f.column()));
    assertThat(result.findings())
        .anyMatch(f ->
            "single_table_cases".equals(f.table())
                && "sub_tag".equals(f.column())
                && "RG005".equals(f.ruleId()));
  }

  private static PGSimpleDataSource readOnlyDataSource() {
    PGSimpleDataSource dataSource = new PGSimpleDataSource();
    dataSource.setUrl(POSTGRES.getJdbcUrl());
    dataSource.setUser("rowguard_ro");
    dataSource.setPassword("rowguard_ro");
    return dataSource;
  }

  private static DataSource selectOnlySpy(DataSource delegate, List<String> recordedQueries) {
    return (DataSource)
        Proxy.newProxyInstance(
            DataSource.class.getClassLoader(),
            new Class<?>[] {DataSource.class},
            (proxy, method, args) -> {
              if ("getConnection".equals(method.getName())) {
                Connection realConn =
                    args == null
                        ? delegate.getConnection()
                        : delegate.getConnection((String) args[0], (String) args[1]);
                return wrapConnection(realConn, recordedQueries);
              }
              return method.invoke(delegate, args);
            });
  }

  private static Connection wrapConnection(Connection realConn, List<String> recordedQueries) {
    return (Connection)
        Proxy.newProxyInstance(
            Connection.class.getClassLoader(),
            new Class<?>[] {Connection.class},
            (proxy, method, args) -> {
              String name = method.getName();
              if ("commit".equals(name)) {
                throw new AssertionError("Read-only scanner must never call Connection.commit()");
              }
              if ("prepareStatement".equals(name)
                  && args != null
                  && args[0] instanceof String sql) {
                assertSelectOnly(sql);
                recordedQueries.add(sql);
              }
              if ("createStatement".equals(name)) {
                Statement realStmt = (Statement) method.invoke(realConn, args);
                return wrapStatement(realStmt, recordedQueries);
              }
              return method.invoke(realConn, args);
            });
  }

  private static Statement wrapStatement(Statement realStmt, List<String> recordedQueries) {
    return (Statement)
        Proxy.newProxyInstance(
            Statement.class.getClassLoader(),
            new Class<?>[] {Statement.class},
            (proxy, method, args) -> {
              String name = method.getName();
              if ((name.startsWith("execute") || "addBatch".equals(name))
                  && args != null
                  && args.length > 0
                  && args[0] instanceof String sql) {
                String normalized = sql.trim().toUpperCase(Locale.ROOT);
                if (!ALLOWED_READ_ONLY_SESSION_SQL.contains(normalized)
                    && !normalized.matches("^SET LOCAL STATEMENT_TIMEOUT = \\d+$")) {
                  assertSelectOnly(sql);
                  recordedQueries.add(sql);
                }
              }
              return method.invoke(realStmt, args);
            });
  }

  private static void assertSelectOnly(String sql) {
    String trimmed = sql == null ? "" : sql.stripLeading().toUpperCase(Locale.ROOT);
    if (!trimmed.startsWith("SELECT")) {
      throw new AssertionError("Non-SELECT SQL executed by scanner: " + sql);
    }
  }

  private static Path resolveDemoSeedSql() {
    Path fromModule = Path.of("../rowguard-demo/seed.sql").toAbsolutePath().normalize();
    if (Files.isRegularFile(fromModule)) {
      return fromModule;
    }
    return Path.of("rowguard-demo/seed.sql").toAbsolutePath().normalize();
  }

  private static Path resolveDemoClassesDir() {
    Path fromModule = Path.of("../rowguard-demo/target/classes").toAbsolutePath().normalize();
    if (Files.isDirectory(fromModule)) {
      return fromModule;
    }
    return Path.of("rowguard-demo/target/classes").toAbsolutePath().normalize();
  }
}
