package com.nacionservicios.emv.redis.cache;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/** Dos "instancias" (dos HybridCacheManager) contra el mismo Redis real. */
@Testcontainers
class HybridCacheIntegrationTest {

    static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379);

    static LettuceConnectionFactory factory;
    static StringRedisTemplate template;
    static RedisMessageListenerContainer listeners;

    @BeforeAll
    static void start() {
        REDIS.start();
        factory = new LettuceConnectionFactory(new RedisStandaloneConfiguration(REDIS.getHost(), REDIS.getMappedPort(6379)));
        factory.afterPropertiesSet();
        template = new StringRedisTemplate(factory);
        template.afterPropertiesSet();
        listeners = new RedisMessageListenerContainer();
        listeners.setConnectionFactory(factory);
        listeners.afterPropertiesSet();
        listeners.start();
    }

    @AfterAll
    static void stop() throws Exception {
        listeners.destroy();
        factory.destroy();
        REDIS.stop();
    }

    static RedisCacheManager redisL2() {
        var m = RedisCacheManager.builder(RedisCacheWriter.create(factory, c -> c.immediateWrites(true)))
                .cacheDefaults(RedisCacheConfiguration.defaultCacheConfig().entryTtl(Duration.ofMinutes(5)))
                .build();
        m.afterPropertiesSet();
        return m;
    }

    /** Una instancia suscripta al canal; con channel distinto cada test queda aislado. */
    static HybridCacheManager instance(String channel, Duration localTtl, boolean subscribed) {
        var bus = new RedisInvalidationChannel(template, channel);
        var manager = new HybridCacheManager(redisL2(), localTtl, 100, bus::publish);
        if (subscribed) {
            bus.subscribe(listeners, manager::onMessage);
        }
        return manager;
    }

    /** La suscripcion es asincrona: se reintenta hasta que B recibe una invalidacion de prueba. */
    static void awaitSubscribed(HybridCacheManager a, HybridCacheManager b) {
        var ca = (HybridCache) a.getCache("warmup");
        var cb = (HybridCache) b.getCache("warmup");
        Awaitility.await().atMost(Duration.ofSeconds(15)).pollInterval(Duration.ofMillis(50)).until(() -> {
            ca.put("w", "1");
            cb.get("w");
            ca.evict("w");
            try {
                Awaitility.await().atMost(Duration.ofMillis(300)).pollInterval(Duration.ofMillis(10))
                        .until(() -> !cb.cachedLocally("w"));
                return true;
            } catch (org.awaitility.core.ConditionTimeoutException e) {
                return false;
            }
        });
    }

    @Test
    void evict_whenInstanceAEvicts_thenBStopsServingTheOldValue() {
        var a = instance("t:evict", Duration.ofMinutes(5), true);
        var b = instance("t:evict", Duration.ofMinutes(5), true);
        awaitSubscribed(a, b);
        a.getCache("users").put("u1", "viejo");
        assertThat(b.getCache("users").get("u1", String.class)).isEqualTo("viejo");
        assertThat(((HybridCache) b.getCache("users")).cachedLocally("u1")).isTrue();

        a.getCache("users").evict("u1");

        Awaitility.await().atMost(Duration.ofSeconds(2)).until(() -> b.getCache("users").get("u1") == null);
    }

    @Test
    void clear_whenInstanceAClears_thenBDropsItsLocalEntries() {
        var a = instance("t:clear", Duration.ofMinutes(5), true);
        var b = instance("t:clear", Duration.ofMinutes(5), true);
        awaitSubscribed(a, b);
        a.getCache("orders").put("o1", "x");
        b.getCache("orders").get("o1");

        a.getCache("orders").clear();

        Awaitility.await().atMost(Duration.ofSeconds(2))
                .until(() -> !((HybridCache) b.getCache("orders")).cachedLocally("o1"));
    }

    @Test
    void get_whenInvalidationIsLost_thenBRefreshesWhenLocalTtlExpires() {
        var a = instance("t:lost", Duration.ofMinutes(5), false);
        var b = instance("t:lost", Duration.ofSeconds(2), false);
        a.getCache("prices").put("p1", "v1");
        assertThat(b.getCache("prices").get("p1", String.class)).isEqualTo("v1");

        a.getCache("prices").put("p1", "v2");

        assertThat(b.getCache("prices").get("p1", String.class)).as("L1 todavia vigente").isEqualTo("v1");
        Awaitility.await().atMost(Duration.ofSeconds(8))
                .until(() -> "v2".equals(b.getCache("prices").get("p1", String.class)));
    }
}
