package com.nacionservicios.emv.outbox;

import io.micrometer.tracing.Tracer;
import java.time.Clock;
import javax.sql.DataSource;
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

/** Inerte sin JdbcTemplate. El relay solo arranca si hay un OutboxSink (lo aporta el starter de cada broker). */
@AutoConfiguration(afterName = {
        "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
        "org.springframework.boot.jdbc.autoconfigure.JdbcTemplateAutoConfiguration",
        "org.springframework.boot.jdbc.autoconfigure.DataSourceTransactionManagerAutoConfiguration",
        "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration",
        "org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration",
        "org.springframework.boot.micrometer.tracing.autoconfigure.MicrometerTracingAutoConfiguration",
        "com.nacionservicios.emv.kafka.autoconfigure.KafkaAutoConfiguration",
        "com.nacionservicios.emv.jms.autoconfigure.RabbitAutoConfiguration",
        "com.nacionservicios.emv.pubsub.autoconfigure.PubsubAutoConfiguration"})
@EnableConfigurationProperties(OutboxProperties.class)
@ConditionalOnClass({JdbcTemplate.class, DataSource.class})
@ConditionalOnProperty(prefix = "app.infra.outbox", name = "enabled", matchIfMissing = true)
public class OutboxAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    Clock outboxClock() {
        return Clock.systemUTC();
    }

    @Bean
    @ConditionalOnMissingBean(TraceparentProvider.class)
    TraceparentProvider noTraceparent() {
        return () -> null;
    }

    @Bean
    @ConditionalOnBean(JdbcTemplate.class)
    @ConditionalOnMissingBean
    OutboxRecorder outboxRecorder(JdbcTemplate jdbc, OutboxProperties props, TraceparentProvider traceparent, Clock clock) {
        return new OutboxRecorder(jdbc, props.tableName(), traceparent, clock);
    }

    @Bean
    @ConditionalOnBean({OutboxRecorder.class, PayloadSerializer.class})
    @ConditionalOnMissingBean
    OutboxEvents outboxEvents(OutboxRecorder recorder, PayloadSerializer serializer) {
        return new OutboxEvents(recorder, serializer);
    }

    @Bean
    @ConditionalOnBean({JdbcTemplate.class, OutboxSink.class, PlatformTransactionManager.class})
    @ConditionalOnMissingBean
    OutboxRelay outboxRelay(JdbcTemplate jdbc, PlatformTransactionManager txm, OutboxSink sink, OutboxProperties props, Clock clock) {
        return new OutboxRelay(jdbc, new TransactionTemplate(txm), sink, props, clock);
    }

    @Bean
    @ConditionalOnBean(OutboxRelay.class)
    @ConditionalOnMissingBean
    OutboxRelayRunner outboxRelayRunner(OutboxRelay relay, OutboxProperties props) {
        return new OutboxRelayRunner(relay, props.pollInterval());
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(Tracer.class)
    static class TracingConfiguration {

        @Bean
        @ConditionalOnBean(Tracer.class)
        @ConditionalOnMissingBean(TraceparentProvider.class)
        TraceparentProvider tracerTraceparent(Tracer tracer) {
            return () -> {
                var span = tracer.currentSpan();
                return span == null ? null : "00-" + span.context().traceId() + "-" + span.context().spanId() + "-01";
            };
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(tools.jackson.databind.json.JsonMapper.class)
    static class JsonConfiguration {

        @Bean
        @ConditionalOnBean(tools.jackson.databind.json.JsonMapper.class)
        @ConditionalOnMissingBean(PayloadSerializer.class)
        PayloadSerializer jsonPayloadSerializer(tools.jackson.databind.json.JsonMapper json) {
            return json::writeValueAsString;
        }
    }
}
