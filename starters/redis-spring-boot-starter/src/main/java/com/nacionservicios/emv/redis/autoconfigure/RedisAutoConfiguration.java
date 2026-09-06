package com.nacionservicios.emv.redis.autoconfigure;

import com.nacionservicios.emv.core.autoconfigure.CoreAutoConfiguration;
import com.nacionservicios.emv.core.idempotency.IdempotencyStore;
import com.nacionservicios.emv.redis.idempotency.RedisIdempotencyStore;
import com.nacionservicios.emv.redis.lock.DistributedLock;
import com.nacionservicios.emv.redis.lock.RedisDistributedLock;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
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
}
