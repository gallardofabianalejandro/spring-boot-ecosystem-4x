package com.nacionservicios.emv.grpc.error;

import com.nacionservicios.emv.errorhandling.catalog.DomainErrorCatalog;
import io.grpc.Status;

import java.util.Optional;

/** Mapeo por defecto: delega en la tabla única de error-handling (la misma que usan REST y GraphQL). */
public class ErrorHandlingDomainErrorMapping implements DomainErrorMapping {

    @Override
    public Optional<MappedError> map(Throwable error) {
        return DomainErrorCatalog.resolve(error).map(entry -> new MappedError(
                Status.Code.valueOf(entry.grpcCode().name()), entry.code(), entry.message()));
    }
}
