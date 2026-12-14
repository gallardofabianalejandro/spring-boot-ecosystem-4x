package com.nacionservicios.emv.grpc.error;

import io.grpc.Status;

/** Resultado de traducir una excepcion: status gRPC, codigo de negocio ({@code ErrorInfo.reason}) y mensaje corto. */
public record MappedError(Status.Code code, String reason, String message) {
}
