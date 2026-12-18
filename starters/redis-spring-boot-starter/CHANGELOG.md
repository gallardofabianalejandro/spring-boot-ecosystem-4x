# Changelog

Formato basado en [Keep a Changelog](https://keepachangelog.com/es-ES/1.0.0/).

## [2.25.0] - 2026-12-18

### Added

- Cache hibrida opt-in (`app.infra.redis.cache.hybrid.enabled=true`): `HybridCacheManager` envuelve el `RedisCacheManager` de Boot con un L1 Caffeine por instancia (`local-ttl`, `local-max-size`); `evict` y `clear` se propagan a las otras instancias por un canal pub/sub de Redis (`channel`). Caffeine es dependencia opcional del starter. Con la cache hibrida las escrituras de Redis son inmediatas (`immediateWrites`).

### Changed

- Las escrituras de la cache Redis son inmediatas por defecto (`app.infra.redis.cache.immediate-writes=true`). Spring Data Redis 4.x escribe en segundo plano: un `put` o `evict` podia volver antes de aplicarse y la lectura siguiente veia el valor viejo (un `@CacheEvict` no se notaba). `immediate-writes=false` vuelve al comportamiento de Boot.

### Fixed

- `RedisAutoConfiguration` declaraba `afterName` con el nombre de clase de Boot 3 (`org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration`), que en Boot 4 ya no existe: el orden no estaba garantizado. Ahora apunta a `org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration` (con test).

## [2.20.0] - 2026-12-17

### Added

- `KeyValueStore` con TTL y compare-and-set por version, y cache segura (#81).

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
