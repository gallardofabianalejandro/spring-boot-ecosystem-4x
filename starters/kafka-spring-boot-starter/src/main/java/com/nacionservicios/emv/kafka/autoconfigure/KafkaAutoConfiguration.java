package com.nacionservicios.emv.kafka.autoconfigure;

import com.nacionservicios.emv.core.idempotency.RequestInProgressException;
import com.nacionservicios.emv.kafka.idempotency.IdempotentKafkaListenerSupport;
import com.nacionservicios.emv.kafka.outbox.KafkaOutboxSink;
import com.nacionservicios.emv.outbox.OutboxSink;
import java.time.Duration;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.Producer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.ProducerFactory;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;

/**
 * Autoconfiguracion Kafka. Se ubica {@code after} la autoconfig propia de
 * Boot para que el {@link KafkaTemplate} del consumidor ya este registrado
 * cuando se evalua el {@code @ConditionalOnBean} del recoverer.
 */
@AutoConfiguration(after = org.springframework.boot.kafka.autoconfigure.KafkaAutoConfiguration.class,
        beforeName = "com.nacionservicios.emv.outbox.OutboxAutoConfiguration")
@EnableConfigurationProperties(KafkaPlatformProperties.class)
@ConditionalOnClass(ConsumerRecord.class)
@ConditionalOnProperty(prefix = "app.infra.kafka", name = "enabled", matchIfMissing = true)
public class KafkaAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(IdempotentKafkaListenerSupport.class)
    public IdempotentKafkaListenerSupport idempotentKafkaListenerSupport() {
        return new IdempotentKafkaListenerSupport();
    }

    @Bean
    @ConditionalOnMissingBean(DeadLetterPublishingRecoverer.class)
    @ConditionalOnBean(KafkaTemplate.class)
    @ConditionalOnProperty(prefix = "app.infra.kafka.dead-letter", name = "enabled", matchIfMissing = true)
    public DeadLetterPublishingRecoverer deadLetterPublishingRecoverer(KafkaTemplate<Object, Object> kafkaTemplate,
                                                                        KafkaPlatformProperties properties) {
        String suffix = properties.deadLetter().suffix();
        return new DeadLetterPublishingRecoverer(kafkaTemplate,
                (record, exception) -> new TopicPartition(record.topic() + suffix, record.partition()));
    }

    /** Reintentos acotados y, si hay recoverer, dead-letter al agotarlos; el servicio puede definir el suyo. */
    @Bean
    @ConditionalOnMissingBean(org.springframework.kafka.listener.CommonErrorHandler.class)
    public org.springframework.kafka.listener.DefaultErrorHandler kafkaErrorHandler(
            org.springframework.beans.factory.ObjectProvider<DeadLetterPublishingRecoverer> recoverer) {
        var handler = new org.springframework.kafka.listener.DefaultErrorHandler(recoverer.getIfAvailable(),
                new org.springframework.util.backoff.FixedBackOff(1000L, 4L));
        handler.setBackOffFunction((record, exception) -> inProgressBackOff(exception));
        return handler;
    }

    /** Un mensaje en curso no es un fallo: se reintenta sin tope (lo acota el TTL de la clave) y no va a la DLT. */
    static org.springframework.util.backoff.BackOff inProgressBackOff(Throwable exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof RequestInProgressException) {
                return new org.springframework.util.backoff.FixedBackOff(10_000L,
                        org.springframework.util.backoff.FixedBackOff.UNLIMITED_ATTEMPTS);
            }
        }
        return null;
    }

    /** El outbox (starter opcional) publica por Kafka con su propio productor de String, sin tocar el KafkaTemplate del servicio. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(OutboxSink.class)
    @ConditionalOnProperty(prefix = "app.infra.kafka.outbox", name = "enabled", havingValue = "true")
    static class OutboxSinkConfiguration {

        @Bean(destroyMethod = "close")
        @ConditionalOnBean(ProducerFactory.class)
        @ConditionalOnMissingBean(name = "outboxKafkaProducer")
        Producer<String, String> outboxKafkaProducer(ProducerFactory<?, ?> boot) {
            var config = new java.util.HashMap<String, Object>(boot.getConfigurationProperties());
            config.put(ProducerConfig.ACKS_CONFIG, "all");
            config.put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true);
            return new KafkaProducer<>(config, new StringSerializer(), new StringSerializer());
        }

        @Bean
        @ConditionalOnMissingBean(OutboxSink.class)
        OutboxSink kafkaOutboxSink(@Qualifier("outboxKafkaProducer") Producer<String, String> producer,
                @Value("${spring.application.name:unknown-service}") String application) {
            return new KafkaOutboxSink(producer, "/" + application, Duration.ofSeconds(10));
        }
    }
}
