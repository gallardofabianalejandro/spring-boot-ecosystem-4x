# Changelog

## [2.16.0] - 2026-12-13

### Added
- `SagaDefinition` (pasos, compensaciones, pivote, `awaits`), `SagaOrchestrator` (`start`, `runDue`, `signal`, `resume`, `find`, `stuck`, `history`), `SagaRunner` (SmartLifecycle) y autoconfiguracion `app.infra.saga.*`.
- Trabajador con lease y `FOR UPDATE SKIP LOCKED`; resultado tardio descartado por version; historial en `saga_step_log`.
