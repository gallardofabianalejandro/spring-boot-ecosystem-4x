package com.nacionservicios.emv.errorhandling.catalog;

import com.nacionservicios.emv.core.idempotency.IdempotencyConflictException;
import com.nacionservicios.emv.core.idempotency.MissingIdempotencyKeyException;
import com.nacionservicios.emv.core.idempotency.RequestInProgressException;
import com.nacionservicios.emv.errorhandling.domain.BaseDomainException;
import com.nacionservicios.emv.errorhandling.domain.ErrorCode;
import com.nacionservicios.emv.errorhandling.errors.CommonErrorCodes;

import java.util.Optional;

/**
 * Tabla unica excepcion de dominio -> codigo de negocio, status HTTP y codigo gRPC, neutral al
 * transporte (sin depender de grpc-java). REST, GraphQL y gRPC la consultan en vez de repetirla.
 */
public final class DomainErrorCatalog {

    private DomainErrorCatalog() {
    }

    /** Mismos nombres que {@code io.grpc.Status.Code}; {@code number()} es el valor del protocolo. */
    public enum GrpcCode {
        INVALID_ARGUMENT(3), DEADLINE_EXCEEDED(4), NOT_FOUND(5), ALREADY_EXISTS(6), PERMISSION_DENIED(7),
        RESOURCE_EXHAUSTED(8), FAILED_PRECONDITION(9), UNIMPLEMENTED(12), INTERNAL(13), UNAVAILABLE(14),
        UNAUTHENTICATED(16);

        private final int number;

        GrpcCode(int number) {
            this.number = number;
        }

        public int number() {
            return number;
        }
    }

    public record Entry(String code, String message, int httpStatus, GrpcCode grpcCode) {
    }

    public static Optional<Entry> resolve(Throwable error) {
        if (error instanceof BaseDomainException domain) {
            var errorCode = domain.errorCode();
            int http = errorCode.httpStatus().value();
            return Optional.of(new Entry(errorCode.code(), domain.getMessage(), http, grpcFromHttp(http)));
        }
        if (error instanceof IdempotencyConflictException) {
            return Optional.of(entryOf(CommonErrorCodes.IDEMPOTENCY_KEY_REUSED, error.getMessage()));
        }
        if (error instanceof MissingIdempotencyKeyException) {
            return Optional.of(entryOf(CommonErrorCodes.IDEMPOTENCY_KEY_MISSING, error.getMessage()));
        }
        if (error instanceof RequestInProgressException) {
            return Optional.of(entryOf(CommonErrorCodes.REQUEST_IN_PROGRESS, error.getMessage()));
        }
        return Optional.empty();
    }

    private static Entry entryOf(ErrorCode errorCode, String message) {
        int http = errorCode.httpStatus().value();
        return new Entry(errorCode.code(), message, http, grpcFromHttp(http));
    }

    /** Respuesta para cualquier excepcion no mapeada: generica, sin detalle interno. */
    public static Entry unexpected() {
        var errorCode = CommonErrorCodes.INTERNAL_SERVER_ERROR;
        return new Entry(errorCode.code(), errorCode.defaultMessage(), errorCode.httpStatus().value(),
                GrpcCode.INTERNAL);
    }

    public static GrpcCode grpcFromHttp(int http) {
        return switch (http) {
            case 400, 422 -> GrpcCode.INVALID_ARGUMENT;
            case 401 -> GrpcCode.UNAUTHENTICATED;
            case 403 -> GrpcCode.PERMISSION_DENIED;
            case 404 -> GrpcCode.NOT_FOUND;
            case 409 -> GrpcCode.ALREADY_EXISTS;
            case 429 -> GrpcCode.RESOURCE_EXHAUSTED;
            case 501 -> GrpcCode.UNIMPLEMENTED;
            case 503 -> GrpcCode.UNAVAILABLE;
            case 504 -> GrpcCode.DEADLINE_EXCEEDED;
            default -> http >= 500 ? GrpcCode.INTERNAL : GrpcCode.FAILED_PRECONDITION;
        };
    }
}
