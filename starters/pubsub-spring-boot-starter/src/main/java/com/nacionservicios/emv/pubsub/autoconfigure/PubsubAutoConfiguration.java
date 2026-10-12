package com.nacionservicios.emv.pubsub.autoconfigure;

import com.google.cloud.spring.pubsub.core.PubSubTemplate;
import com.nacionservicios.emv.pubsub.deadletter.PubsubDeadLetterPublisher;
import com.nacionservicios.emv.pubsub.support.IdempotentPubsubAckSupport;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * Auto-configuración para Google Cloud Pub/Sub. Se ubica {@code after} la
 * autoconfig de Spring Cloud GCP para que el {@link PubSubTemplate} ya esté
 * registrado cuando se evalúa el {@code @ConditionalOnBean} del publisher de
 * dead-letter. Se referencia por nombre porque spring-cloud-gcp-autoconfigure
 * es opcional y puede no estar en el classpath.
 *
 * Esta configuración NO crea el {@code PubSubTemplate}, ni topics, ni
 * subscriptions (eso es spring-cloud-gcp + infraestructura): aporta las
 * properties del platform y los dos helpers de plataforma.
 */
@AutoConfiguration(afterName = "com.google.cloud.spring.autoconfigure.pubsub.GcpPubSubAutoConfiguration")
@EnableConfigurationProperties(PubsubPlatformProperties.class)
@ConditionalOnClass(PubSubTemplate.class)
@ConditionalOnProperty(prefix = "app.infra.pubsub", name = "enabled", matchIfMissing = true)
public class PubsubAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(IdempotentPubsubAckSupport.class)
    public IdempotentPubsubAckSupport idempotentPubsubAckSupport() {
        return new IdempotentPubsubAckSupport();
    }

    @Bean
    @ConditionalOnMissingBean(PubsubDeadLetterPublisher.class)
    @ConditionalOnBean(PubSubTemplate.class)
    @ConditionalOnProperty(prefix = "app.infra.pubsub.dead-letter", name = "enabled", matchIfMissing = true)
    public PubsubDeadLetterPublisher pubsubDeadLetterPublisher(PubSubTemplate pubSubTemplate,
                                                               PubsubPlatformProperties properties) {
        return new PubsubDeadLetterPublisher(pubSubTemplate, properties.deadLetter());
    }
}
