package com.nacionservicios.emv.redis.idempotency;

import com.nacionservicios.emv.core.idempotency.IdempotencyStore;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.Optional;

/**
 * Implementación distribuida de {@link IdempotencyStore} sobre Redis.
 * {@code tryAcquire} usa {@code SET key value NX EX ttl} — atómico, sin
 * necesidad de un lock externo para evitar la carrera entre réplicas.
 */
public class RedisIdempotencyStore implements IdempotencyStore {

    private static final String KEY_PREFIX = "idempotency:";
    private static final String IN_PROGRESS = "IN_PROGRESS";
    private static final String COMPLETED = "COMPLETED";
    private static final Duration COMPLETED_TTL = Duration.ofDays(1);

    private final StringRedisTemplate redisTemplate;

    public RedisIdempotencyStore(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    public boolean tryAcquire(String idempotencyKey, Duration ttl) {
        Boolean acquired = redisTemplate.opsForValue().setIfAbsent(key(idempotencyKey), IN_PROGRESS, ttl);
        return Boolean.TRUE.equals(acquired);
    }

    @Override
    public void markCompleted(String idempotencyKey) {
        redisTemplate.opsForValue().set(key(idempotencyKey), COMPLETED, COMPLETED_TTL);
    }

    @Override
    public void release(String idempotencyKey) {
        redisTemplate.delete(key(idempotencyKey));
    }

    @Override
    public Optional<IdempotencyStatus> statusOf(String idempotencyKey) {
        String value = redisTemplate.opsForValue().get(key(idempotencyKey));
        return value == null ? Optional.empty() : Optional.of(IdempotencyStatus.valueOf(value));
    }

    private String key(String idempotencyKey) {
        return KEY_PREFIX + idempotencyKey;
    }
}
