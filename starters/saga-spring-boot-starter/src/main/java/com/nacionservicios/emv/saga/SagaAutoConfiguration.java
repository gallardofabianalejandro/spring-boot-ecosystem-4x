package com.nacionservicios.emv.saga;

import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/** Inerte sin JdbcTemplate, gestor de transacciones y JsonMapper. Las sagas se declaran como beans {@code SagaDefinition}. */
@AutoConfiguration(afterName = {
        "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
        "org.springframework.boot.jdbc.autoconfigure.JdbcTemplateAutoConfiguration",
        "org.springframework.boot.jdbc.autoconfigure.DataSourceTransactionManagerAutoConfiguration",
        "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration",
        "org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration"})
@EnableConfigurationProperties(SagaProperties.class)
@ConditionalOnClass({JdbcTemplate.class, DataSource.class, JsonMapper.class})
@ConditionalOnProperty(prefix = "app.infra.saga", name = "enabled", matchIfMissing = true)
public class SagaAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    Clock sagaClock() {
        return Clock.systemUTC();
    }

    @Bean
    @ConditionalOnBean({JdbcTemplate.class, PlatformTransactionManager.class, JsonMapper.class})
    @ConditionalOnMissingBean
    SagaOrchestrator sagaOrchestrator(JdbcTemplate jdbc, PlatformTransactionManager txm, JsonMapper json,
            SagaProperties props, Clock clock, ObjectProvider<SagaDefinition<?>> definitions,
            ObjectProvider<SagaObserver> observer) {
        return new SagaOrchestrator(jdbc, new TransactionTemplate(txm), json, props, clock,
                definitions.orderedStream().toList(), observer.getIfAvailable(() -> SagaObserver.NOOP));
    }

    @Bean
    @ConditionalOnBean(SagaOrchestrator.class)
    @ConditionalOnMissingBean
    SagaRunner sagaRunner(SagaOrchestrator orchestrator, SagaProperties props) {
        return new SagaRunner(orchestrator, props);
    }

    /** Timer por paso con Micrometer. Sin MeterRegistry no se registra nada. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(MeterRegistry.class)
    static class MetricsConfiguration {

        @Bean
        @ConditionalOnBean(MeterRegistry.class)
        @ConditionalOnMissingBean(SagaObserver.class)
        SagaObserver sagaObserver(MeterRegistry registry) {
            return new MicrometerSagaObserver(registry);
        }
    }
}
