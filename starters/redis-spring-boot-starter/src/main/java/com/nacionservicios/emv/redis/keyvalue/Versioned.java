package com.nacionservicios.emv.redis.keyvalue;

/** Valor y la version con la que se leyo o escribio; la version crece con cada escritura. */
public record Versioned<V>(V value, long version) {
}
