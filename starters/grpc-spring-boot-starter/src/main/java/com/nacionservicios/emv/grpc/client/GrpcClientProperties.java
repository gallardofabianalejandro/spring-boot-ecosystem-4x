package com.nacionservicios.emv.grpc.client;

import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;
import java.util.Map;

/** Cliente gRPC: deadline global, canales nombrados y retry. Cuelga de {@code app.infra.grpc.client}. */
public record GrpcClientProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("2s") Duration defaultDeadline,
        Map<String, Channel> channels
) {

    public GrpcClientProperties {
        channels = channels == null ? Map.of() : channels;
    }

    /** Canal nombrado: {@code address} acepta cualquier target gRPC (host:puerto, dns:///host:puerto). */
    public record Channel(
            String address,
            @DefaultValue("false") boolean plaintext,
            Duration deadline,
            @DefaultValue Retry retry
    ) {
        public Channel {
            retry = retry == null ? new Retry(false, 3, Duration.ofMillis(100), Duration.ofSeconds(2), 2.0) : retry;
        }
    }

    /** Retry transparente de gRPC solo para UNAVAILABLE; activarlo solo en canales con llamadas idempotentes. */
    public record Retry(
            @DefaultValue("false") boolean enabled,
            @DefaultValue("3") int maxAttempts,
            @DefaultValue("100ms") Duration initialBackoff,
            @DefaultValue("2s") Duration maxBackoff,
            @DefaultValue("2.0") double backoffMultiplier
    ) {
    }
}
