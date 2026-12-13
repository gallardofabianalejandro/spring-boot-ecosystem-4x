package com.nacionservicios.emv.core.idempotency;

/** Convierte el resultado de la accion a texto (para guardarlo) y de vuelta (para devolverlo en un reintento). */
public interface ResultCodec<T> {

    String encode(T value);

    T decode(String text);
}
