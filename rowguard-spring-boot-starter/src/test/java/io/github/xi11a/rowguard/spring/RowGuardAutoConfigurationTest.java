package io.github.xi11a.rowguard.spring;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManagerFactory;
import java.lang.reflect.Proxy;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class RowGuardAutoConfigurationTest {

  private final ApplicationContextRunner contextRunner =
      new ApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(RowGuardAutoConfiguration.class))
          .withBean(DataSource.class, RowGuardAutoConfigurationTest::stubDataSource)
          .withBean(
              EntityManagerFactory.class, RowGuardAutoConfigurationTest::stubEntityManagerFactory);

  @Test
  void registersScannerAndEndpointWhenExposedAndEnabled() {
    contextRunner
        .withPropertyValues("management.endpoints.web.exposure.include=rowguard")
        .run(ctx -> {
          assertThat(ctx).hasSingleBean(RowGuardProperties.class);
          assertThat(ctx).hasSingleBean(RowGuardScanner.class);
          assertThat(ctx).hasSingleBean(RowGuardEndpoint.class);
          assertThat(ctx.getBean(RowGuardProperties.class).isRedactValues()).isTrue();
        });
  }

  @Test
  void backsOffWhenDisabledViaProperty() {
    contextRunner
        .withPropertyValues(
            "rowguard.enabled=false", "management.endpoints.web.exposure.include=rowguard")
        .run(ctx -> {
          assertThat(ctx).doesNotHaveBean(RowGuardScanner.class);
          assertThat(ctx).doesNotHaveBean(RowGuardEndpoint.class);
        });
  }

  private static DataSource stubDataSource() {
    return (DataSource)
        Proxy.newProxyInstance(
            DataSource.class.getClassLoader(),
            new Class<?>[] {DataSource.class},
            (proxy, method, args) ->
                switch (method.getName()) {
                  case "hashCode" -> System.identityHashCode(proxy);
                  case "equals" -> proxy == args[0];
                  case "toString" -> "StubDataSource";
                  default -> null;
                });
  }

  private static EntityManagerFactory stubEntityManagerFactory() {
    return (EntityManagerFactory)
        Proxy.newProxyInstance(
            EntityManagerFactory.class.getClassLoader(),
            new Class<?>[] {EntityManagerFactory.class},
            (proxy, method, args) ->
                switch (method.getName()) {
                  case "hashCode" -> System.identityHashCode(proxy);
                  case "equals" -> proxy == args[0];
                  case "toString" -> "StubEntityManagerFactory";
                  case "isOpen" -> Boolean.TRUE;
                  default -> null;
                });
  }
}
