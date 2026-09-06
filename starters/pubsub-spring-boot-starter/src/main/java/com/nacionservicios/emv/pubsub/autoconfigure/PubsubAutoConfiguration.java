package com.nacionservicios.emv.pubsub.autoconfigure;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * Auto-configuración para Google Cloud Pub/Sub. Se activa solo si:
 *
 * 1. {@code app.infra.pubsub.enabled=true} (default: true)
 *
 * Esta configuración NO proporciona beans de Pub/Sub en sí (eso ya lo hace
 * spring-cloud-gcp-starter-pubsub). Solo registra las propiedades del platform
 * para que el consumidor pueda tunar el deadline de ACK y otras opciones.
 *
 * El helper {@code IdempotentPubsubAckSupport} no requiere que ningún bean
 * esté presente: funciona standalone usando {@code IdempotencyStore.tryAcquire()}
 * del core-starter.
 */
@AutoConfiguration
@EnableConfigurationProperties(PubsubPlatformProperties.class)
@ConditionalOnProperty(prefix = "app.infra.pubsub", name = "enabled", matchIfMissing = true)
public class PubsubAutoConfiguration {
    // No beans: solo properties. El consumidor trae PubSubTemplate directamente
    // del spring-cloud-gcp-starter-pubsub y lo usa con IdempotentPubsubAckSupport.
}
