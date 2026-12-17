package com.nacionservicios.emv.redis.keyvalue;

import java.time.Duration;
import java.util.Optional;

/**
 * Almacen clave-valor con TTL y escritura condicional por version (compare-and-set), para estado de corta vida por
 * usuario como una cesta. La version 0 significa "no existe": {@code putIfVersion(k, 0, v, ttl)} crea solo si falta.
 */
public interface KeyValueStore<V> {

    Optional<Versioned<V>> get(String key);

    /** Escritura incondicional (la ultima gana); devuelve la nueva version. */
    Versioned<V> put(String key, V value, Duration ttl);

    /** Escribe solo si la version actual es {@code expectedVersion}; vacio si otro la cambio antes. */
    Optional<Versioned<V>> putIfVersion(String key, long expectedVersion, V value, Duration ttl);

    /** Borra solo si la version actual es {@code expectedVersion}: limpiar la cesta no pisa una cesta mas nueva. */
    boolean deleteIfVersion(String key, long expectedVersion);

    void delete(String key);
}
