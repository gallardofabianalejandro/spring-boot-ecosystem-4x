# Changelog

Formato basado en [Keep a Changelog](https://keepachangelog.com/es-ES/1.0.0/).

## [2.0.0] - 2026-09-06

### Added
- Primera versión del ecosistema Boot 4 / Java 25. Consolida `MDCLoggingFilter`
  duplicado entre `reconciliation_reporting_svc` y `TheOneReconcilliator`.
- `IdempotencyStore` como puerto formal, con `InMemoryIdempotencyStore` de default.
- `GracefulShutdownLifecycle` (`SmartLifecycle`) para captura de SIGTERM.
- `IdempotencyKeyGenerator` (SHA-256 determinístico).
