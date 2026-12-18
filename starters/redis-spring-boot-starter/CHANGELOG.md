# Changelog

Formato basado en [Keep a Changelog](https://keepachangelog.com/es-ES/1.0.0/).

## [Unreleased]

### Added
- Cache hibrida opt-in (`app.infra.redis.cache.hybrid.enabled=true`): `HybridCacheManager` envuelve el `RedisCacheManager` de Boot con un L1 Caffeine por instancia (`local-ttl`, `local-max-size`); `evict` y `clear` se propagan a las otras instancias por un canal pub/sub de Redis (`channel`). Caffeine es dependencia opcional del starter. Con la cache hibrida las escrituras de Redis son inmediatas (`immediateWrites`).

## [2.0.0] - 2026-09-06

### Added
- `RedisIdempotencyStore`, implementación de `IdempotencyStore` (core) sobre Redis
  — operaciones `SET NX` atómicas vía `StringRedisTemplate`.
- `RedisDistributedLock`, lock distribuido sobre Redis con TTL configurable.
- `RedisPlatformProperties` para configurar TTLs y activación de componentes.
- `RedisAutoConfiguration` que se evalúa ANTES de `CoreAutoConfiguration`
  para que cuando Redis esté presente, su `IdempotencyStore` gane sobre el
  in-memory default.
- Patrón `@ConditionalOnClass` para ser inerte sin `spring-boot-starter-data-redis`
  en el consumidor.
