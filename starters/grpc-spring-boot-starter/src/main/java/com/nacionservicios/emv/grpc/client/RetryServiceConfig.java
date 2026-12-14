package com.nacionservicios.emv.grpc.client;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/** Arma el service config de gRPC con una retryPolicy que reintenta solo UNAVAILABLE en todos los metodos. */
final class RetryServiceConfig {

    private RetryServiceConfig() {
    }

    static Map<String, Object> of(GrpcClientProperties.Retry retry) {
        Map<String, Object> policy = Map.of(
                "maxAttempts", (double) retry.maxAttempts(),
                "initialBackoff", seconds(retry.initialBackoff()),
                "maxBackoff", seconds(retry.maxBackoff()),
                "backoffMultiplier", retry.backoffMultiplier(),
                "retryableStatusCodes", List.of("UNAVAILABLE"));
        return Map.of("methodConfig", List.of(Map.of("name", List.of(Map.of()), "retryPolicy", policy)));
    }

    private static String seconds(Duration d) {
        return String.format("%d.%09ds", d.getSeconds(), d.getNano());
    }
}
