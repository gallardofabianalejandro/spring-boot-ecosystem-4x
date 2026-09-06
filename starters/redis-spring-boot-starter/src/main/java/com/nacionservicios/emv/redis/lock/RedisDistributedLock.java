package com.nacionservicios.emv.redis.lock;

import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;

/** Mismo patrón SETNX atómico que {@code RedisIdempotencyStore}, con su propio namespace de clave. */
public class RedisDistributedLock implements DistributedLock {

    private static final String KEY_PREFIX = "lock:";
    private static final String LOCKED = "LOCKED";

    private final StringRedisTemplate redisTemplate;

    public RedisDistributedLock(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    public boolean tryLock(String key, Duration ttl) {
        Boolean acquired = redisTemplate.opsForValue().setIfAbsent(KEY_PREFIX + key, LOCKED, ttl);
        return Boolean.TRUE.equals(acquired);
    }

    @Override
    public void unlock(String key) {
        redisTemplate.delete(KEY_PREFIX + key);
    }
}
