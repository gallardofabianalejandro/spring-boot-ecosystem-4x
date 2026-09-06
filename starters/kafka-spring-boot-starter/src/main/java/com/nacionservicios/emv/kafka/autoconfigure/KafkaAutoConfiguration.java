package com.nacionservicios.emv.kafka.autoconfigure;

import com.nacionservicios.emv.kafka.idempotency.IdempotentKafkaListenerSupport;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;

/**
 * Autoconfiguracion Kafka. Se ubica {@code after} la autoconfig propia de
 * Boot para que el {@link KafkaTemplate} del consumidor ya este registrado
 * cuando se evalua el {@code @ConditionalOnBean} del recoverer.
 */
@AutoConfiguration(after = org.springframework.boot.kafka.autoconfigure.KafkaAutoConfiguration.class)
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
}
