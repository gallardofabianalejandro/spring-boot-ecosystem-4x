package com.nacionservicios.emv.redis.cache;

/** Quien es el dueno del dato cacheado (tenant y usuario, por ejemplo); lo implementa el servicio con su contexto de seguridad. */
@FunctionalInterface
public interface CacheScopeProvider {

    String scope();
}
