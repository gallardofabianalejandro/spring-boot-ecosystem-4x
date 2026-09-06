package com.nacionservicios.emv.pubsub.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Propiedades de configuración para Google Cloud Pub/Sub.
 *
 * Prefijo: {@code app.infra.pubsub}. Record con {@code @DefaultValue} del binder.
 * {@code ackDeadline} default a PT10S (10 segundos).
 */
@ConfigurationProperties(prefix = "app.infra.pubsub")
public record PubsubPlatformProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("PT10S") Duration ackDeadline
) {
}
