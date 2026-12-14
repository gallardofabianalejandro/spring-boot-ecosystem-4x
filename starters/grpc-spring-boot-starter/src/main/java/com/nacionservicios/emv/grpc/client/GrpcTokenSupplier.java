package com.nacionservicios.emv.grpc.client;

import java.util.function.Supplier;

/** Token a enviar en llamadas salientes (con o sin prefijo "Bearer "); nulo o vacio = usar el entrante. */
@FunctionalInterface
public interface GrpcTokenSupplier extends Supplier<String> {
}
