# Changelog

Formato basado en [Keep a Changelog](https://keepachangelog.com/es-ES/1.0.0/).

## [2.16.0] - 2026-12-13

### Added
- Idempotencia por request con resultado guardado: `IdempotentExecutor` (una accion como maximo una vez por clave; el reintento con la misma huella devuelve el resultado, otra huella falla con `IdempotencyConflictException`, en curso con `RequestInProgressException`, y si la accion falla la clave se libera), puerto `IdempotentRequestStore`, `ResultCodec`, `Fingerprint` y `InMemoryIdempotentRequestStore`.

## [2.1.0] - 2026-09-13

### Added
- Claves de MDC de mensajería en `AppConstants.Mdc`: `MESSAGE_ID` (`messageId`),
  `MESSAGING_SOURCE` (`messagingSource`) e `IDEMPOTENCY_KEY` (`idempotencyKey`). Las usan
  las clases base de listener de los starters de Kafka y Pub/Sub, para que un consumidor de
  mensajería loguee con la misma convención que el `MdcCorrelationIdFilter` de HTTP.

### Notes
- Cambio puramente aditivo: constantes nuevas, sin beans ni properties nuevas.

## [2.0.0] - 2026-09-06

### Added
- Primera versión del ecosistema Boot 4 / Java 25. Consolida `MDCLoggingFilter`
  duplicado entre `reconciliation_reporting_svc` y `TheOneReconcilliator`.
- `IdempotencyStore` como puerto formal, con `InMemoryIdempotencyStore` de default.
- `GracefulShutdownLifecycle` (`SmartLifecycle`) para captura de SIGTERM.
- `IdempotencyKeyGenerator` (SHA-256 determinístico).
