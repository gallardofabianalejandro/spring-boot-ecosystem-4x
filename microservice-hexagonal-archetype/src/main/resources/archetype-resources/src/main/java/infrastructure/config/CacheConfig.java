package ${package}.infrastructure.config;

import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Configuration;

/** Activa @Cacheable; el almacen (Redis) y el TTL salen de spring.cache.* (ver application.yml). */
@Configuration
@EnableCaching
public class CacheConfig {
}
