package com.nacionservicios.emv.redis.keyvalue;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.json.JsonMapper;

@Testcontainers
class RedisKeyValueStoreIntegrationTest {

    record Cart(String user, int items) {
    }

    static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379).withCommand("redis-server", "--appendonly", "yes", "--appendfsync", "everysec");

    static LettuceConnectionFactory factory;
    static RedisKeyValueStore<Cart> store;

    @BeforeAll
    static void start() {
        REDIS.start();
        factory = new LettuceConnectionFactory(new RedisStandaloneConfiguration(REDIS.getHost(), REDIS.getMappedPort(6379)));
        factory.afterPropertiesSet();
        var template = new StringRedisTemplate(factory);
        template.afterPropertiesSet();
        store = new RedisKeyValueStore<>(template, JsonMapper.builder().build(), Cart.class, "cart");
    }

    @AfterAll
    static void stop() {
        factory.destroy();
        REDIS.stop();
    }

    @Test
    void get_whenMissing_thenEmpty() {
        assertThat(store.get("nadie")).isEmpty();
    }

    @Test
    void put_whenWrittenTwice_thenVersionGrowsAndValueIsTheLast() {
        var v1 = store.put("u1", new Cart("u1", 1), Duration.ofMinutes(5));
        var v2 = store.put("u1", new Cart("u1", 2), Duration.ofMinutes(5));

        assertThat(v2.version()).isGreaterThan(v1.version());
        assertThat(store.get("u1")).get().extracting(Versioned::value).isEqualTo(new Cart("u1", 2));
    }

    @Test
    void putIfVersion_whenVersionMatches_thenWritesAndWhenStale_thenRejects() {
        var v = store.put("u2", new Cart("u2", 1), Duration.ofMinutes(5));

        assertThat(store.putIfVersion("u2", v.version(), new Cart("u2", 2), Duration.ofMinutes(5))).isPresent();
        assertThat(store.putIfVersion("u2", v.version(), new Cart("u2", 3), Duration.ofMinutes(5))).isEmpty();
        assertThat(store.get("u2")).get().extracting(Versioned::value).isEqualTo(new Cart("u2", 2));
    }

    @Test
    void putIfVersion_whenExpectedZeroAndAbsent_thenCreatesOnlyOnce() {
        assertThat(store.putIfVersion("u3", 0, new Cart("u3", 1), Duration.ofMinutes(5))).isPresent();
        assertThat(store.putIfVersion("u3", 0, new Cart("u3", 9), Duration.ofMinutes(5))).isEmpty();
    }

    @Test
    void deleteIfVersion_whenCartChangedAfterTheOrder_thenKeepsTheNewerCart() {
        var placed = store.put("u4", new Cart("u4", 2), Duration.ofMinutes(5));
        store.putIfVersion("u4", placed.version(), new Cart("u4", 3), Duration.ofMinutes(5));

        assertThat(store.deleteIfVersion("u4", placed.version())).as("version vieja: no limpia").isFalse();
        assertThat(store.get("u4")).isPresent();
        assertThat(store.deleteIfVersion("u4", store.get("u4").orElseThrow().version())).isTrue();
        assertThat(store.get("u4")).isEmpty();
    }

    @Test
    void put_whenTtlExpires_thenTheEntryDisappears() {
        store.put("u5", new Cart("u5", 1), Duration.ofMillis(300));

        org.awaitility.Awaitility.await().atMost(Duration.ofSeconds(5)).until(() -> store.get("u5").isEmpty());
    }

    @Test
    void putIfVersion_whenManyWritersRace_thenExactlyOneWinsPerVersion() throws Exception {
        var base = store.put("u6", new Cart("u6", 0), Duration.ofMinutes(5));
        var wins = new AtomicInteger();
        try (var pool = Executors.newFixedThreadPool(8)) {
            var tasks = IntStream.range(0, 8).<Callable<Void>>mapToObj(i -> () -> {
                if (store.putIfVersion("u6", base.version(), new Cart("u6", i + 1), Duration.ofMinutes(5)).isPresent()) {
                    wins.incrementAndGet();
                }
                return null;
            }).toList();
            for (var f : pool.invokeAll(tasks)) {
                f.get();
            }
        }
        assertThat(wins.get()).isEqualTo(1);
    }
}
