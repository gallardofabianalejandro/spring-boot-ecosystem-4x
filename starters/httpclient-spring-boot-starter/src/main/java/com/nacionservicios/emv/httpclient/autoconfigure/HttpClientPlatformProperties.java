package com.nacionservicios.emv.httpclient.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuración del RestClient. Propiedades de infraestructura compartida
 * para cliente HTTP — no para configurar endpoints específicos.
 *
 * <p>Prefijo: {@code app.infra.httpclient}
 */
@ConfigurationProperties(prefix = "app.infra.httpclient")
public record HttpClientPlatformProperties(
        @DefaultValue("true") boolean enabled
) {
}
