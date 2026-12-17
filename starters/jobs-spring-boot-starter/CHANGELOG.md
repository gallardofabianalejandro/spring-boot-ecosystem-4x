# Changelog

## [2.22.0] - 2026-12-17

### Added
- `JobQueue` (`enqueue`, `enqueueAt`, `runDue`, `find`, `stuck`, `retry`), `JobHandler`, `JobRunner` (SmartLifecycle) y autoconfiguracion `app.infra.jobs.*`.
- Lease con `FOR UPDATE SKIP LOCKED`; resultado tardio descartado por version.
