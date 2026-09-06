package com.nacionservicios.emv.grpc.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuración del servidor gRPC. Propiedades de infraestructura compartida.
 *
 * <p>Prefijo: {@code app.infra.grpc}
 */
@ConfigurationProperties(prefix = "app.infra.grpc")
public record GrpcPlatformProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("true") boolean mdcPropagationEnabled
) {
}
