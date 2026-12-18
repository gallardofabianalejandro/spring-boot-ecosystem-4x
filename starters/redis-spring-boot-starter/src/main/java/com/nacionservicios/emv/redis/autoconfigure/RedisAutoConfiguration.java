package com.nacionservicios.emv.redis.autoconfigure;

import com.nacionservicios.emv.core.autoconfigure.CoreAutoConfiguration;
import com.nacionservicios.emv.core.idempotency.IdempotencyStore;
import com.nacionservicios.emv.redis.idempotency.RedisIdempotencyStore;
import com.nacionservicios.emv.redis.lock.DistributedLock;
import com.nacionservicios.emv.redis.lock.RedisDistributedLock;
import com.nacionservicios.emv.redis.cache.CacheScopeProvider;
import com.nacionservicios.emv.redis.cache.ScopedKeyGenerator;
import com.nacionservicios.emv.redis.cache.HybridCacheManager;
import com.nacionservicios.emv.redis.cache.RedisInvalidationChannel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * {@code before = CoreAutoConfiguration.class} para que, cuando Redis esté
 * presente, su {@link IdempotencyStore} se procese primero y el
 * {@code @ConditionalOnMissingBean} del core retroceda — sin esto, el orden
 * de las auto-configuraciones podría dejar ganando al in-memory del core.
 * {@code afterName} apunta a la auto-configuración de Redis de Spring Boot
 * para asegurar que {@link StringRedisTemplate} ya exista.
 */
@AutoConfiguration(
        before = CoreAutoConfiguration.class,
        afterName = "org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration"
)
@EnableConfigurationProperties(RedisPlatformProperties.class)
@ConditionalOnClass(RedisConnectionFactory.class)
@ConditionalOnProperty(prefix = "app.infra.redis", name = "enabled", matchIfMissing = true)
public class RedisAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(IdempotencyStore.class)
    public IdempotencyStore redisIdempotencyStore(StringRedisTemplate redisTemplate) {
        return new RedisIdempotencyStore(redisTemplate);
    }

    @Bean
    @ConditionalOnMissingBean(DistributedLock.class)
    @ConditionalOnProperty(prefix = "app.infra.redis.distributed-lock", name = "enabled", matchIfMissing = true)
    public DistributedLock redisDistributedLock(StringRedisTemplate redisTemplate) {
        return new RedisDistributedLock(redisTemplate);
    }

    /** Clave de cache con alcance: usar con {@code @Cacheable(keyGenerator = "scopedKeyGenerator")}. */
    @Bean("scopedKeyGenerator")
    @ConditionalOnMissingBean(name = "scopedKeyGenerator")
    public ScopedKeyGenerator scopedKeyGenerator(ObjectProvider<CacheScopeProvider> scope) {
        return new ScopedKeyGenerator(scope.getIfAvailable());
    }

    /** TTL por cache: {@code app.infra.redis.cache.ttl.<nombre>=PT1M}; el resto usa spring.cache.redis.time-to-live. */
    @Bean
    @ConditionalOnClass(RedisCacheManagerBuilderCustomizer.class)
    public RedisCacheManagerBuilderCustomizer perCacheTtlCustomizer(RedisPlatformProperties props) {
        return builder -> {
            if (props.cache() != null && props.cache().ttl() != null) {
                props.cache().ttl().forEach((name, ttl) -> builder.withCacheConfiguration(name,
                        RedisCacheConfiguration.defaultCacheConfig().entryTtl(ttl)));
            }
        };
    }

    /**
     * Escrituras inmediatas: por defecto Spring Data Redis escribe en segundo plano, un put/evict puede volver antes de
     * aplicarse y la lectura siguiente ve el valor viejo. Se desactiva con app.infra.redis.cache.immediate-writes=false.
     */
    @Bean
    @ConditionalOnClass(RedisCacheManagerBuilderCustomizer.class)
    @ConditionalOnBean(RedisConnectionFactory.class)
    @ConditionalOnProperty(prefix = "app.infra.redis.cache", name = "immediate-writes", matchIfMissing = true)
    public RedisCacheManagerBuilderCustomizer immediateWritesCustomizer(RedisConnectionFactory factory) {
        return builder -> builder.cacheWriter(RedisCacheWriter.create(factory, c -> c.immediateWrites(true)));
    }

    /** Cache hibrida (opt-in): envuelve el RedisCacheManager de Boot con un L1 Caffeine. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass({Caffeine.class, RedisCacheManager.class})
    @ConditionalOnProperty(prefix = "app.infra.redis.cache.hybrid", name = "enabled", havingValue = "true")
    static class HybridCacheConfiguration {

        @Bean
        @ConditionalOnMissingBean(RedisMessageListenerContainer.class)
        RedisMessageListenerContainer hybridCacheListenerContainer(RedisConnectionFactory factory) {
            var container = new RedisMessageListenerContainer();
            container.setConnectionFactory(factory);
            return container;
        }

        @Bean
        static BeanPostProcessor hybridCacheManagerPostProcessor(
                ObjectProvider<StringRedisTemplate> template,
                ObjectProvider<RedisMessageListenerContainer> container,
                ObjectProvider<RedisPlatformProperties> props) {
            return new BeanPostProcessor() {
                @Override
                public Object postProcessAfterInitialization(Object bean, String beanName) {
                    if (!(bean instanceof RedisCacheManager redis)) {
                        return bean;
                    }
                    var hybrid = props.getObject().cache().hybrid();
                    var channel = new RedisInvalidationChannel(template.getObject(), hybrid.channel());
                    var manager = new HybridCacheManager(redis, hybrid.localTtl(), hybrid.localMaxSize(), channel::publish);
                    channel.subscribe(container.getObject(), manager::onMessage);
                    return manager;
                }
            };
        }
    }
}
