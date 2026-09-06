package com.nacionservicios.emv.jms.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Properties del starter JMS/AMQP, prefijo unificado {@code app.infra.jms}.
 * Cubre dos ramas independientes: IBM MQ (JMS) y RabbitMQ (AMQP).
 */
@ConfigurationProperties(prefix = "app.infra.jms")
public record JmsPlatformProperties(
        @DefaultValue("true") boolean enabled,
        IbmMq ibmMq,
        Rabbit rabbit
) {

    /** Sin grupos anidados en el binder, quedan null: se completan con sus defaults acá. */
    public JmsPlatformProperties {
        ibmMq = ibmMq != null ? ibmMq : new IbmMq(false);
        rabbit = rabbit != null ? rabbit : new Rabbit(false);
    }

    public record IbmMq(
            @DefaultValue("false") boolean enabled
    ) {
    }

    public record Rabbit(
            @DefaultValue("false") boolean enabled
    ) {
    }
}
