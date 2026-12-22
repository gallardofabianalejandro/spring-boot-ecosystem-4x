# Changelog

## [2.28.0] - 2026-12-22

### Fixed

- Cada trabajo se reclama recien al ejecutarlo: antes el lease del lote corria mientras los anteriores se procesaban y otro worker podia ejecutarlo dos veces.

### Changed

- `JobRunner` usa `PollingLifecycle` de core.

## [2.22.0] - 2026-12-17

### Added
- `JobQueue` (`enqueue`, `enqueueAt`, `runDue`, `find`, `stuck`, `retry`), `JobHandler`, `JobRunner` (SmartLifecycle) y autoconfiguracion `app.infra.jobs.*`.
- Lease con `FOR UPDATE SKIP LOCKED`; resultado tardio descartado por version.
