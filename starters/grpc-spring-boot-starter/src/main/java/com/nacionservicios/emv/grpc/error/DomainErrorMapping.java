package com.nacionservicios.emv.grpc.error;

import java.util.Optional;

/** Traduce una excepcion de dominio; vacio si no la reconoce (la llamada termina en INTERNAL). */
@FunctionalInterface
public interface DomainErrorMapping {

    Optional<MappedError> map(Throwable error);
}
