# Changelog

## [2.20.0] - 2026-12-17

### Changed

- Ajustes del release junto a outbox y redis (#81).

## [2.16.0] - 2026-12-13

### Added
- `SagaDefinition` (pasos, compensaciones, pivote, `awaits`), `SagaOrchestrator` (`start`, `runDue`, `signal`, `resume`, `find`, `stuck`, `history`), `SagaRunner` (SmartLifecycle) y autoconfiguracion `app.infra.saga.*`.
- Trabajador con lease y `FOR UPDATE SKIP LOCKED`; resultado tardio descartado por version; historial en `saga_step_log`.
