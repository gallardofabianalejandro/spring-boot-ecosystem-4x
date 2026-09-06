package com.nacionservicios.emv.kafka.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Properties del starter de Kafka, prefijo unificado {@code app.infra.kafka}.
 */
@ConfigurationProperties(prefix = "app.infra.kafka")
public record KafkaPlatformProperties(
        @DefaultValue("true") boolean enabled,
        Outbox outbox,
        DeadLetter deadLetter
) {

    /** Sin grupos anidados en el binder, quedan null: se completan con sus defaults acá. */
    public KafkaPlatformProperties {
        outbox = outbox != null ? outbox : new Outbox(false);
        deadLetter = deadLetter != null ? deadLetter : new DeadLetter(true, "-dlq");
    }

    public record Outbox(
            @DefaultValue("false") boolean enabled
    ) {
    }

    public record DeadLetter(
            @DefaultValue("true") boolean enabled,
            @DefaultValue("-dlq") String suffix
    ) {
    }
}
