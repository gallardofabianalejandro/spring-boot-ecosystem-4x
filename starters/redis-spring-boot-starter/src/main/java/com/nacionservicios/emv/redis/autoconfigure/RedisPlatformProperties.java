package com.nacionservicios.emv.redis.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Prefijo unificado {@code app.infra.redis}. Se llama {@code RedisPlatformProperties}
 * (no {@code RedisProperties}) para no chocar con la clase de Spring Boot del
 * mismo nombre en {@code org.springframework.boot.autoconfigure.data.redis}.
 */
@ConfigurationProperties(prefix = "app.infra.redis")
public record RedisPlatformProperties(
        @DefaultValue("true") boolean enabled,
        Cache cache,
        Lock distributedLock
) {

    public record Cache(
            @DefaultValue("PT10M") Duration defaultTtl,
            java.util.Map<String, Duration> ttl,
            @DefaultValue Hybrid hybrid
    ) {
    }

    /** Cache hibrida opt-in: L1 Caffeine local + L2 Redis, con invalidacion por pub/sub. */
    public record Hybrid(
            @DefaultValue("false") boolean enabled,
            @DefaultValue("PT30S") Duration localTtl,
            @DefaultValue("1000") long localMaxSize,
            @DefaultValue("app:cache:invalidate") String channel
    ) {
    }

    public record Lock(
            @DefaultValue("true") boolean enabled
    ) {
    }
}
