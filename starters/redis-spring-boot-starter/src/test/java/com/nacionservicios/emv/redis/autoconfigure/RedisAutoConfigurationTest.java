package com.nacionservicios.emv.redis.autoconfigure;

import com.nacionservicios.emv.core.idempotency.IdempotencyStore;
import com.nacionservicios.emv.redis.idempotency.RedisIdempotencyStore;
import com.nacionservicios.emv.redis.lock.DistributedLock;
import com.nacionservicios.emv.redis.lock.RedisDistributedLock;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Carga nuestra auto-configuración de Redis. Registra {@code StringRedisTemplate}
 * y {@code RedisConnectionFactory} de forma perezosa (Lettuce no conecta hasta el
 * primer comando), así que estos tests no requieren un servidor Redis real.
 */
class RedisAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(RedisAutoConfiguration.class));

    @Test
    void whenEnabled_thenRegistersIdempotencyStoreAndDistributedLock() {
        contextRunner
                .withUserConfiguration(StringRedisTemplateConfig.class)
                .run(context -> {
                    assertThat(context).hasSingleBean(IdempotencyStore.class);
                    assertThat(context.getBean(IdempotencyStore.class)).isInstanceOf(RedisIdempotencyStore.class);
                    assertThat(context).hasSingleBean(DistributedLock.class);
                    assertThat(context.getBean(DistributedLock.class)).isInstanceOf(RedisDistributedLock.class);
                });
    }

    @Test
    void scopedKeyGenerator_isRegisteredAndUsesTheScopeProviderWhenPresent() {
        contextRunner
                .withUserConfiguration(StringRedisTemplateConfig.class)
                .withBean(com.nacionservicios.emv.redis.cache.CacheScopeProvider.class, () -> () -> "t1:alice")
                .run(context -> {
                    var gen = context.getBean("scopedKeyGenerator", com.nacionservicios.emv.redis.cache.ScopedKeyGenerator.class);
                    assertThat(gen.generate(this, Object.class.getDeclaredMethod("toString")).toString()).startsWith("t1:alice:");
                });
    }

    @Test
    void perCacheTtlCustomizer_isRegisteredWhenTtlsAreConfigured() {
        contextRunner
                .withUserConfiguration(StringRedisTemplateConfig.class)
                .withPropertyValues("app.infra.redis.cache.ttl.profile=PT1M")
                .run(context -> assertThat(context).hasSingleBean(
                        org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer.class));
    }

    @Test
    void hybridCache_whenNotEnabled_thenCacheManagerIsLeftAlone() {
        contextRunner
                .withUserConfiguration(StringRedisTemplateConfig.class, RedisCacheManagerConfig.class)
                .run(context -> assertThat(context.getBean(org.springframework.cache.CacheManager.class))
                        .isInstanceOf(org.springframework.data.redis.cache.RedisCacheManager.class));
    }

    @Test
    void hybridCache_whenCaffeineIsNotOnTheClasspath_thenCacheManagerIsLeftAlone() {
        contextRunner
                .withClassLoader(new org.springframework.boot.test.context.FilteredClassLoader(
                        com.github.benmanes.caffeine.cache.Caffeine.class))
                .withUserConfiguration(StringRedisTemplateConfig.class, RedisCacheManagerConfig.class)
                .withPropertyValues("app.infra.redis.cache.hybrid.enabled=true")
                .run(context -> assertThat(context.getBean(org.springframework.cache.CacheManager.class))
                        .isInstanceOf(org.springframework.data.redis.cache.RedisCacheManager.class));
    }

    @Test
    void hybridCache_whenEnabled_thenWrapsTheRedisCacheManager() {
        contextRunner
                .withUserConfiguration(StringRedisTemplateConfig.class, RedisCacheManagerConfig.class)
                .withPropertyValues("app.infra.redis.cache.hybrid.enabled=true",
                        "app.infra.redis.cache.hybrid.local-ttl=PT5S")
                .run(context -> {
                    assertThat(context.getBean(org.springframework.cache.CacheManager.class))
                            .isInstanceOf(com.nacionservicios.emv.redis.cache.HybridCacheManager.class);
                    assertThat(context.getBean(org.springframework.cache.CacheManager.class).getCache("x"))
                            .isInstanceOf(com.nacionservicios.emv.redis.cache.HybridCache.class);
                });
    }

    private Object cacheWriterAfterCustomizers(org.springframework.context.ApplicationContext context) {
        var builder = org.springframework.data.redis.cache.RedisCacheManager.builder(
                context.getBean(org.springframework.data.redis.connection.RedisConnectionFactory.class));
        context.getBeansOfType(org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer.class)
                .values().forEach(c -> c.customize(builder));
        return org.springframework.test.util.ReflectionTestUtils.getField(builder, "cacheWriter");
    }

    @Test
    void redisCache_whenDefaults_thenWritesAreImmediate() {
        contextRunner
                .withUserConfiguration(StringRedisTemplateConfig.class, RedisCacheManagerConfig.class)
                .run(context -> {
                    var writer = cacheWriterAfterCustomizers(context);
                    assertThat(org.springframework.test.util.ReflectionTestUtils.getField(writer, "asynchronousWrites"))
                            .isEqualTo(false);
                });
    }

    @Test
    void redisCache_whenImmediateWritesDisabled_thenBootDefaultWriterIsKept() {
        contextRunner
                .withUserConfiguration(StringRedisTemplateConfig.class, RedisCacheManagerConfig.class)
                .withPropertyValues("app.infra.redis.cache.immediate-writes=false")
                .run(context -> assertThat(org.springframework.test.util.ReflectionTestUtils
                        .getField(cacheWriterAfterCustomizers(context), "asynchronousWrites")).isEqualTo(true));
    }

    @Test
    void hybridCache_whenEnabled_thenRedisWritesAreImmediate() {
        contextRunner
                .withUserConfiguration(StringRedisTemplateConfig.class, RedisCacheManagerConfig.class)
                .withPropertyValues("app.infra.redis.cache.hybrid.enabled=true")
                .run(context -> {
                    var builder = org.springframework.data.redis.cache.RedisCacheManager.builder(
                            context.getBean(org.springframework.data.redis.connection.RedisConnectionFactory.class));
                    context.getBeansOfType(org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer.class)
                            .values().forEach(c -> c.customize(builder));
                    var writer = org.springframework.test.util.ReflectionTestUtils.getField(builder, "cacheWriter");
                    assertThat(org.springframework.test.util.ReflectionTestUtils.getField(writer, "asynchronousWrites"))
                            .isEqualTo(false);
                });
    }

    @Configuration
    static class RedisCacheManagerConfig {
        @Bean
        org.springframework.data.redis.connection.RedisConnectionFactory redisConnectionFactory() {
            return new org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory("localhost", 6379);
        }

        /** Sin autoarranque: el test no abre ninguna conexion. */
        @Bean
        org.springframework.data.redis.listener.RedisMessageListenerContainer listenerContainer(
                org.springframework.data.redis.connection.RedisConnectionFactory factory) {
            var c = new org.springframework.data.redis.listener.RedisMessageListenerContainer();
            c.setConnectionFactory(factory);
            c.setAutoStartup(false);
            return c;
        }

        @Bean
        org.springframework.data.redis.cache.RedisCacheManager cacheManager(
                org.springframework.data.redis.connection.RedisConnectionFactory factory) {
            return org.springframework.data.redis.cache.RedisCacheManager.create(factory);
        }
    }

    @Test
    void whenDisabledByProperty_thenNoBeans() {
        contextRunner
                .withUserConfiguration(StringRedisTemplateConfig.class)
                .withPropertyValues("app.infra.redis.enabled=false")
                .run(context -> {
                    assertThat(context).doesNotHaveBean(IdempotencyStore.class);
                    assertThat(context).doesNotHaveBean(DistributedLock.class);
                });
    }

    @Test
    void distributedLock_whenDisabledByProperty_thenOnlyIdempotencyStoreRemains() {
        contextRunner
                .withUserConfiguration(StringRedisTemplateConfig.class)
                .withPropertyValues("app.infra.redis.distributed-lock.enabled=false")
                .run(context -> {
                    assertThat(context).hasSingleBean(IdempotencyStore.class);
                    assertThat(context).doesNotHaveBean(DistributedLock.class);
                });
    }

    @Test
    void idempotencyStore_whenUserBeanPresent_thenBacksOff() {
        contextRunner
                .withUserConfiguration(StringRedisTemplateConfig.class, CustomIdempotencyStoreConfig.class)
                .run(context -> assertThat(context.getBean(IdempotencyStore.class))
                        .isInstanceOf(NoOpIdempotencyStore.class));
    }

    @Test
    void distributedLock_whenUserBeanPresent_thenBacksOff() {
        contextRunner
                .withUserConfiguration(StringRedisTemplateConfig.class, CustomDistributedLockConfig.class)
                .run(context -> assertThat(context.getBean(DistributedLock.class))
                        .isInstanceOf(NoOpDistributedLock.class));
    }

    @Configuration
    static class CustomIdempotencyStoreConfig {
        @Bean
        IdempotencyStore idempotencyStore() {
            return new NoOpIdempotencyStore();
        }
    }

    @Configuration
    static class CustomDistributedLockConfig {
        @Bean
        DistributedLock distributedLock() {
            return new NoOpDistributedLock();
        }
    }

    /** Test doubles distintos de las implementaciones Redis, solo para probar el back-off. */
    static class NoOpIdempotencyStore implements IdempotencyStore {
        @Override
        public boolean tryAcquire(String idempotencyKey, Duration ttl) {
            return true;
        }

        @Override
        public void markCompleted(String idempotencyKey) {
        }

        @Override
        public void release(String idempotencyKey) {
        }

        @Override
        public Optional<IdempotencyStatus> statusOf(String idempotencyKey) {
            return Optional.empty();
        }
    }

    static class NoOpDistributedLock implements DistributedLock {
        @Override
        public boolean tryLock(String key, Duration ttl) {
            return true;
        }

        @Override
        public void unlock(String key) {
        }
    }

    @Configuration
    static class StringRedisTemplateConfig {
        @Bean
        StringRedisTemplate stringRedisTemplate() {
            // StringRedisTemplate dummy: constructora sin parámetros, no intenta conectar
            return new StringRedisTemplate() {
                // Override necesario para evitar NPE en afterPropertiesSet()
                @Override
                public void afterPropertiesSet() {
                    // No hacer nada
                }
            };
        }
    }
}
