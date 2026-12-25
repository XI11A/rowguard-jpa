package io.github.xi11a.rowguard.junit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.xi11a.rowguard.model.ColumnSummary;
import io.github.xi11a.rowguard.model.Finding;
import io.github.xi11a.rowguard.model.Meta;
import io.github.xi11a.rowguard.model.ScanResult;
import io.github.xi11a.rowguard.model.Severity;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Id;
import jakarta.persistence.metamodel.ManagedType;
import jakarta.persistence.metamodel.Metamodel;
import java.io.PrintWriter;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLFeatureNotSupportedException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.opentest4j.AssertionFailedError;

class RowGuardAssertionsTest {

  @Entity
  static class SampleAlpha {
    @Id long id;
  }

  @Entity
  static class SampleBeta {
    @Id long id;
  }

  @Test
  void extractsSortedManagedClassesFromEntityManagerFactory() {
    EntityManagerFactory emf =
        fakeEntityManagerFactory(
            Set.of(SampleBeta.class, SampleAlpha.class),
            Map.of(
                "hibernate.default_schema", "hr",
                "hibernate.physical_naming_strategy", "spring"));

    assertThat(RowGuardAssertions.extractManagedClasses(emf))
        .containsExactly(SampleAlpha.class, SampleBeta.class);

    assertThat(RowGuardAssertions.buildGuard(emf, dummyDataSource(), null).build()).isNotNull();
  }

  @Test
  void rejectsEmptyMetamodel() {
    EntityManagerFactory emptyEmf = fakeEntityManagerFactory(Set.of(), Map.of());

    assertThatThrownBy(() -> RowGuardAssertions.extractManagedClasses(emptyEmf))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("no managed Java classes");
  }

  @Test
  void assertCleanRespectsSeverityThresholdAndFormatsConsoleTable() {
    ScanResult warningOnly =
        new ScanResult(
            new Meta(
                "0.2.0-SNAPSHOT",
                Instant.parse("2026-12-25T00:00:00Z"),
                Instant.parse("2026-12-25T00:00:01Z"),
                1000L,
                "PostgreSQL",
                "16.6",
                "public",
                1,
                1,
                List.of("RG004"),
                false),
            List.of(new ColumnSummary("SampleAlpha", "sample_alpha", "reason", "RG004", 2L, 1)),
            List.of(
                new Finding(
                    "RG004",
                    Severity.WARNING,
                    "SampleAlpha",
                    "public",
                    "sample_alpha",
                    "reason",
                    "reason",
                    Map.of("id", 9L),
                    null,
                    "Column 'reason' is NULL",
                    "UPDATE \"public\".\"sample_alpha\" SET \"reason\" = 'n/a' WHERE \"reason\" IS NULL;",
                    "Backfill NULL rows.")),
            List.of());

    RowGuardAssertions.assertClean(warningOnly, Severity.ERROR);

    assertThatThrownBy(() -> RowGuardAssertions.assertClean(warningOnly, Severity.WARNING))
        .isInstanceOf(AssertionFailedError.class)
        .hasMessageContaining("RG004")
        .hasMessageContaining("SampleAlpha.reason")
        .hasMessageContaining("id=9")
        .hasMessageContaining("WARN: 2 bad row(s)");
  }

  private static EntityManagerFactory fakeEntityManagerFactory(
      Set<Class<?>> managedClasses, Map<String, Object> properties) {
    Set<ManagedType<?>> managedTypes =
        managedClasses.stream()
            .map(RowGuardAssertionsTest::fakeManagedType)
            .collect(java.util.stream.Collectors.toSet());

    Metamodel metamodel =
        (Metamodel)
            Proxy.newProxyInstance(
                RowGuardAssertionsTest.class.getClassLoader(),
                new Class<?>[] {Metamodel.class},
                (proxy, method, args) -> {
                  if ("getManagedTypes".equals(method.getName())) {
                    return managedTypes;
                  }
                  throw new UnsupportedOperationException(method.getName());
                });

    return (EntityManagerFactory)
        Proxy.newProxyInstance(
            RowGuardAssertionsTest.class.getClassLoader(),
            new Class<?>[] {EntityManagerFactory.class},
            (proxy, method, args) -> {
              if ("getMetamodel".equals(method.getName())) {
                return metamodel;
              }
              if ("getProperties".equals(method.getName())) {
                return properties;
              }
              throw new UnsupportedOperationException(method.getName());
            });
  }

  private static ManagedType<?> fakeManagedType(Class<?> javaType) {
    return (ManagedType<?>)
        Proxy.newProxyInstance(
            RowGuardAssertionsTest.class.getClassLoader(),
            new Class<?>[] {ManagedType.class},
            (proxy, method, args) ->
                switch (method.getName()) {
                  case "getJavaType" -> javaType;
                  case "hashCode" -> System.identityHashCode(proxy);
                  case "equals" -> proxy == args[0];
                  case "toString" -> "FakeManagedType[" + javaType.getName() + "]";
                  default -> throw new UnsupportedOperationException(method.getName());
                });
  }

  private static DataSource dummyDataSource() {
    return new DataSource() {
      @Override
      public Connection getConnection() {
        throw new UnsupportedOperationException();
      }

      @Override
      public Connection getConnection(String username, String password) {
        throw new UnsupportedOperationException();
      }

      @Override
      public PrintWriter getLogWriter() {
        return null;
      }

      @Override
      public void setLogWriter(PrintWriter out) {}

      @Override
      public void setLoginTimeout(int seconds) {}

      @Override
      public int getLoginTimeout() {
        return 0;
      }

      @Override
      public Logger getParentLogger() throws SQLFeatureNotSupportedException {
        throw new SQLFeatureNotSupportedException();
      }

      @Override
      public <T> T unwrap(Class<T> iface) {
        throw new UnsupportedOperationException();
      }

      @Override
      public boolean isWrapperFor(Class<?> iface) {
        return false;
      }
    };
  }
}
