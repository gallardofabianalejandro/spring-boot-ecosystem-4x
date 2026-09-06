package com.nacionservicios.emv.core.idempotency;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Implementación default, solo para una única réplica o para tests. En
 * cualquier despliegue con más de una réplica (el caso normal en Kubernetes,
 * ver ADR-010) hay que traer redis-spring-boot-starter o
 * persistence-spring-boot-starter, que sobreescriben este bean vía
 * {@code @ConditionalOnMissingBean}.
 */
public class InMemoryIdempotencyStore implements IdempotencyStore {

    private record Entry(IdempotencyStatus status, Instant expiresAt) {
    }

    private final Map<String, Entry> entries = new ConcurrentHashMap<>();

    @Override
    public boolean tryAcquire(String idempotencyKey, Duration ttl) {
        Instant now = Instant.now();
        Entry[] winner = new Entry[1];
        entries.compute(idempotencyKey, (key, existing) -> {
            if (existing != null && existing.status() == IdempotencyStatus.COMPLETED) {
                return existing;
            }
            if (existing != null && existing.expiresAt().isAfter(now)) {
                return existing;
            }
            Entry fresh = new Entry(IdempotencyStatus.IN_PROGRESS, now.plus(ttl));
            winner[0] = fresh;
            return fresh;
        });
        return winner[0] != null;
    }

    @Override
    public void markCompleted(String idempotencyKey) {
        entries.put(idempotencyKey, new Entry(IdempotencyStatus.COMPLETED, Instant.MAX));
    }

    @Override
    public void release(String idempotencyKey) {
        entries.remove(idempotencyKey);
    }

    @Override
    public Optional<IdempotencyStatus> statusOf(String idempotencyKey) {
        return Optional.ofNullable(entries.get(idempotencyKey)).map(Entry::status);
    }
}
