package com.nacionservicios.emv.core.idempotency;

import java.time.Duration;
import java.util.Optional;

/**
 * Puerto de idempotencia. El core provee {@link InMemoryIdempotencyStore}
 * como default de bajo compromiso (solo válido para una única réplica); los
 * starters de redis y persistence aportan implementaciones distribuidas —
 * ambos declaran su bean con {@code @ConditionalOnMissingBean(IdempotencyStore.class)}
 * para que el consumidor pueda reemplazarlo sin tocar código de negocio.
 */
public interface IdempotencyStore {

    /**
     * Marca la clave como "en curso" de forma atómica. Devuelve {@code true}
     * si esta llamada ganó la carrera (primera vez que se ve la clave o el
     * intento anterior expiró); {@code false} si ya hay un procesamiento
     * vigente o completado para esa clave.
     */
    boolean tryAcquire(String idempotencyKey, Duration ttl);

    /** Marca la clave como completada — evita reprocesar aunque no haya expirado el TTL. */
    void markCompleted(String idempotencyKey);

    /** Libera la clave — usar en el catch de un fallo para permitir un retry inmediato. */
    void release(String idempotencyKey);

    Optional<IdempotencyStatus> statusOf(String idempotencyKey);

    enum IdempotencyStatus {
        IN_PROGRESS,
        COMPLETED
    }
}
