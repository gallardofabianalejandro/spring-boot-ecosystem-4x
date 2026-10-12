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
        @DefaultValue("PT10S") Duration ackDeadline,
        DeadLetter deadLetter
) {

    /** Sin grupos anidados en el binder, quedan null: se completan con sus defaults acá. */
    public PubsubPlatformProperties {
        deadLetter = deadLetter != null ? deadLetter : new DeadLetter(true, "-dlq", 5, null);
    }

    /**
     * Dead-letter del lado de la aplicación (re-publicación explícita vía
     * {@code PubSubTemplate}). NO configura el {@code deadLetterPolicy} nativo de
     * la subscription: eso es infraestructura (Terraform/gcloud), ver el README.
     *
     * {@code maxDeliveryAttempts} debe coincidir con el de la política nativa
     * cuando exista, porque el contador de entregas solo lo publica el broker si
     * la subscription tiene {@code deadLetterPolicy}.
     */
    public record DeadLetter(
            @DefaultValue("true") boolean enabled,
            @DefaultValue("-dlq") String suffix,
            @DefaultValue("5") int maxDeliveryAttempts,
            String topic
    ) {
    }
}
