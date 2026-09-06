package com.nacionservicios.emv.redis.lock;

import java.time.Duration;

/**
 * Puerto simple de lock distribuido. Sin bean por defecto en el core —
 * solo lo aporta este starter (u otro con Redis/DB disponible).
 */
public interface DistributedLock {

    boolean tryLock(String key, Duration ttl);

    void unlock(String key);
}
