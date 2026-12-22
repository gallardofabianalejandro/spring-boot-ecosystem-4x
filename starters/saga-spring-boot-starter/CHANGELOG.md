# Changelog

## [2.28.0] - 2026-12-22

### Fixed

- Cada saga se reclama recien al avanzar su paso: antes el lease del lote corria mientras las anteriores se procesaban y un paso podia ejecutarse dos veces.

### Changed

- `SagaRunner` usa `PollingLifecycle` de core.

## [2.27.0] - 2026-12-21

### Added
- `SagaContext.onCommit`: escrituras locales (por ejemplo eventos en el outbox) en la misma transaccion que el avance de la saga.

### Fixed
- Con resultado incierto (intentos agotados, plazo de `awaits` vencido o `cancel` de un paso ya intentado) tambien se compensa el paso actual. Antes un cobro autorizado cuya respuesta se perdia no se reembolsaba. **Las compensaciones deben tolerar que no haya nada que deshacer.**

## [2.26.0] - 2026-12-18

### Added
- Operacion: metricas Micrometer (timer `saga.step`, gauge `saga.instances` por estado), `SagaHealthIndicator` (sagas atascadas; DOWN por encima de `max-stuck`, fuera de liveness y readiness), `cancel(id)` para compensar una saga que espera o corre sin paso en curso antes del pivote, `purge` y limpieza periodica de sagas terminadas (`retention`, `purge-interval`, `purge-batch-size`), y `countByStatus()`. `SagaObserver` permite medir con otra libreria. Sin cambios de esquema.
- Senal temprana: `signal` sobre un paso `awaits` que la saga todavia no alcanzo ya no se descarta. Se registra en `saga_step_log` (sin tablas nuevas ni migracion), aplica su `update` a los datos y la saga cruza el paso sin quedar en `WAITING`. Antes, un webhook de pago que llegaba durante un reintento del paso anterior se perdia y la saga compensaba por plazo vencido un pago que si se hizo.

## [2.20.0] - 2026-12-17

### Changed

- Ajustes del release junto a outbox y redis (#81).

## [2.16.0] - 2026-12-13

### Added
- `SagaDefinition` (pasos, compensaciones, pivote, `awaits`), `SagaOrchestrator` (`start`, `runDue`, `signal`, `resume`, `find`, `stuck`, `history`), `SagaRunner` (SmartLifecycle) y autoconfiguracion `app.infra.saga.*`.
- Trabajador con lease y `FOR UPDATE SKIP LOCKED`; resultado tardio descartado por version; historial en `saga_step_log`.
