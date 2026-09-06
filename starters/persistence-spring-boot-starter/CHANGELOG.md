# Changelog

Formato basado en [Keep a Changelog](https://keepachangelog.com/es-ES/1.0.0/).

## [2.0.0] - 2026-09-06

### Added
- `BaseAuditableEntity` (`@MappedSuperclass`) + `ConfigurableAuditorAware` —
  reemplaza el `AuditAwareImpl` triplicado de `easybytesAccounts`
  (accounts/cards/loans).
- `JdbcIdempotencyStore`, implementación de `IdempotencyStore` (core) sobre
  una tabla propia — opt-in vía `app.infra.persistence.idempotency.enabled`.
- `PersistenceAutoConfiguration` con auditoria JPA apagable por separado del
  resto del starter.
