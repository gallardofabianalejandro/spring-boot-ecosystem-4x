package com.nacionservicios.emv.httpclient.autoconfigure;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuración del RestClient de la plataforma. Propiedades de infraestructura compartida
 * para cliente HTTP — no para configurar endpoints específicos.
 *
 * <p>Prefijo: {@code app.infra.httpclient}. Sin timeouts un servicio lento deja colgados los hilos del llamador
 * (con Virtual Threads no se agotan, pero la petición del usuario espera igual), por eso hay valores por defecto.
 *
 * @param connectTimeout     tiempo máximo para abrir la conexión
 * @param readTimeout        tiempo máximo esperando la respuesta
 * @param relayAuthorization si es {@code true}, reenvía el {@code Authorization} de la petición entrante en las
 *                           llamadas salientes (servicio que actúa en nombre del usuario); por defecto no reenvía nada
 */
@ConfigurationProperties(prefix = "app.infra.httpclient")
public record HttpClientPlatformProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("2s") Duration connectTimeout,
        @DefaultValue("3s") Duration readTimeout,
        @DefaultValue("false") boolean relayAuthorization
) {
}
