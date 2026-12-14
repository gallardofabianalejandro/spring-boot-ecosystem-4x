package com.nacionservicios.emv.grpc.context;

import io.grpc.Metadata;

import java.util.Optional;

/** Metadata {@code idempotency-key}: mismo nombre que el header HTTP, en minusculas. */
public final class GrpcIdempotency {

    public static final Metadata.Key<String> KEY =
            Metadata.Key.of("idempotency-key", Metadata.ASCII_STRING_MARSHALLER);

    private GrpcIdempotency() {
    }

    public static Optional<String> read(Metadata headers) {
        String value = headers.get(KEY);
        return value == null || value.isBlank() ? Optional.empty() : Optional.of(value.trim());
    }
}
