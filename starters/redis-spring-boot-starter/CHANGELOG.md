# Changelog

Formato basado en [Keep a Changelog](https://keepachangelog.com/es-ES/1.0.0/).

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
