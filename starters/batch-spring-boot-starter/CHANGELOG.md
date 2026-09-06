# Changelog

## [2.0.0] - 2026-09-06

### Added
- Starter inicial para Spring Batch con Boot 4.1.1 / Java 25.
- `BatchPlatformProperties` record con `enabled`, `distributedLock.enabled` y `distributedLock.defaultLockAtMostFor`.
- `BatchAutoConfiguration` con `@ConditionalOnClass(LockProvider.class)` y `@ConditionalOnBean(LockProvider.class)`.
- Soporte de distributed locking via ShedLock (versión 7.10.0).
- Auto-configuración solo se activa si un `LockProvider` real está presente en el contexto.

### Notes
- El starter registra las propiedades pero NO proporciona beans de Batch ni un LockProvider (deben venir de otros starters/configuración).
- Cada tarea batch que necesite distributed locking debe anotarse con `@SchedulerLock` manualmente.
