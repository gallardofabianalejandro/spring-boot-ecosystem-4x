# Changelog

Formato basado en [Keep a Changelog](https://keepachangelog.com/es-ES/1.0.0/).

## [2.19.0] - 2026-12-16

### Added

- `InboxExecutor`: Inbox transaccional (la marca y el efecto en una misma transaccion; el ACK va despues del commit) (#80).

## [2.18.0] - 2026-12-14

### Added

- Soporte de `@Idempotent` en controladores MVC con el header `Idempotency-Key` (#79).

## [2.16.0] - 2026-12-13

### Added
- `JdbcIdempotentRequestStore` (PostgreSQL, claim atomico con INSERT ... ON CONFLICT) con `app.infra.persistence.idempotency.enabled=true`; script `db/idempotency/idempotent_requests.sql`. Gana al store en memoria del core.

## [2.0.0] - 2026-09-06

### Added
- `BaseAuditableEntity` (`@MappedSuperclass`) + `ConfigurableAuditorAware` —
  reemplaza el `AuditAwareImpl` triplicado de `easybytesAccounts`
  (accounts/cards/loans).
- `JdbcIdempotencyStore`, implementación de `IdempotencyStore` (core) sobre
  una tabla propia — opt-in vía `app.infra.persistence.idempotency.enabled`.
- `PersistenceAutoConfiguration` con auditoria JPA apagable por separado del
  resto del starter.
