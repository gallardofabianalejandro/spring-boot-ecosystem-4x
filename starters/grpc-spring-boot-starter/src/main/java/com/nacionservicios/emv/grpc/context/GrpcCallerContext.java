package com.nacionservicios.emv.grpc.context;

import io.grpc.Context;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Datos del llamante de la llamada gRPC en curso, accesibles desde el handler sin pasar por la firma. */
public final class GrpcCallerContext {

    public static final Context.Key<Caller> CALLER = Context.key("emv-grpc-caller");
    public static final Context.Key<String> IDEMPOTENCY_KEY = Context.key("emv-grpc-idempotency-key");

    private GrpcCallerContext() {
    }

    /** Identidad validada: sujeto, claims, scopes y el token original (para reenviarlo en llamadas salientes). */
    public record Caller(String subject, Map<String, Object> claims, Set<String> scopes, String token) {
    }

    public static Optional<Caller> caller() {
        return Optional.ofNullable(CALLER.get());
    }

    public static Optional<String> subject() {
        return caller().map(Caller::subject);
    }

    public static Optional<String> bearerToken() {
        return caller().map(Caller::token);
    }

    public static Optional<String> idempotencyKey() {
        return Optional.ofNullable(IDEMPOTENCY_KEY.get());
    }
}
