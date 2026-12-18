# Changelog

## [Unreleased]

### Added
- Senal temprana: `signal` sobre un paso `awaits` que la saga todavia no alcanzo ya no se descarta. Se registra en `saga_step_log` (sin tablas nuevas ni migracion), aplica su `update` a los datos y la saga cruza el paso sin quedar en `WAITING`. Antes, un webhook de pago que llegaba durante un reintento del paso anterior se perdia y la saga compensaba por plazo vencido un pago que si se hizo.

## [2.20.0] - 2026-12-17

### Changed

- Ajustes del release junto a outbox y redis (#81).

## [2.16.0] - 2026-12-13

### Added
- `SagaDefinition` (pasos, compensaciones, pivote, `awaits`), `SagaOrchestrator` (`start`, `runDue`, `signal`, `resume`, `find`, `stuck`, `history`), `SagaRunner` (SmartLifecycle) y autoconfiguracion `app.infra.saga.*`.
- Trabajador con lease y `FOR UPDATE SKIP LOCKED`; resultado tardio descartado por version; historial en `saga_step_log`.
