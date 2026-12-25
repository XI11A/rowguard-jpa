package io.github.xi11a.rowguard.spring;

import jakarta.persistence.EntityManagerFactory;
import javax.sql.DataSource;
import org.springframework.boot.actuate.autoconfigure.endpoint.condition.ConditionalOnAvailableEndpoint;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * Spring Boot auto-configuration wiring {@link RowGuardScanner} and the read-only {@link
 * RowGuardEndpoint} when JPA {@link EntityManagerFactory} and {@link DataSource} beans are active.
 */
@AutoConfiguration(
    afterName = {
      "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration",
      "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration"
    })
@ConditionalOnClass({EntityManagerFactory.class, DataSource.class})
@ConditionalOnProperty(
    prefix = "rowguard",
    name = "enabled",
    havingValue = "true",
    matchIfMissing = true)
@EnableConfigurationProperties(RowGuardProperties.class)
public class RowGuardAutoConfiguration {

  /**
   * Creates a default {@link RowGuardScanner} when {@link EntityManagerFactory} and {@link
   * DataSource} exist.
   */
  @Bean
  @ConditionalOnMissingBean
  @ConditionalOnBean({EntityManagerFactory.class, DataSource.class})
  public RowGuardScanner rowGuardScanner(
      EntityManagerFactory entityManagerFactory,
      DataSource dataSource,
      RowGuardProperties properties) {
    return new RowGuardScanner(entityManagerFactory, dataSource, properties);
  }

  /** Exposes the read-only {@code /actuator/rowguard} endpoint when available. */
  @Bean
  @ConditionalOnMissingBean
  @ConditionalOnBean(RowGuardScanner.class)
  @ConditionalOnAvailableEndpoint(endpoint = RowGuardEndpoint.class)
  public RowGuardEndpoint rowGuardEndpoint(RowGuardScanner scanner) {
    return new RowGuardEndpoint(scanner);
  }
}
