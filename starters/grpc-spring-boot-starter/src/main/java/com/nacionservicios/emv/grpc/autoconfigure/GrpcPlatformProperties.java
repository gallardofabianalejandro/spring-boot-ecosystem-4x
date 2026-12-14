package com.nacionservicios.emv.grpc.autoconfigure;

import com.nacionservicios.emv.grpc.client.GrpcClientProperties;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Configuración gRPC, prefijo {@code app.infra.grpc}.
 */
@ConfigurationProperties(prefix = "app.infra.grpc")
public record GrpcPlatformProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("true") boolean mdcPropagationEnabled,
        @DefaultValue("true") boolean idempotencyEnabled,
        @DefaultValue Auth auth,
        @DefaultValue Errors errors,
        @DefaultValue GrpcClientProperties client
) {

    public GrpcPlatformProperties {
        auth = auth == null ? new Auth(true, null, null) : auth;
        errors = errors == null ? new Errors(true, null) : errors;
        client = client == null ? new GrpcClientProperties(true, Duration.ofSeconds(2), null) : client;
    }

    /** Autenticación JWT: solo aplica si hay un JwtDecoder; {@code requiredScopes} se indexa por servicio o método. */
    public record Auth(
            @DefaultValue("true") boolean enabled,
            List<String> publicMethods,
            Map<String, List<String>> requiredScopes
    ) {
        public static final List<String> DEFAULT_PUBLIC_METHODS = List.of(
                "grpc.health.v1.Health/*",
                "grpc.reflection.v1.ServerReflection/*",
                "grpc.reflection.v1alpha.ServerReflection/*");

        public Auth {
            publicMethods = publicMethods == null ? DEFAULT_PUBLIC_METHODS : publicMethods;
            requiredScopes = requiredScopes == null ? Map.of() : requiredScopes;
        }
    }

    /** Mapeo de errores; {@code domain} nulo usa el nombre del servicio gRPC. */
    public record Errors(@DefaultValue("true") boolean enabled, String domain) {
    }
}
