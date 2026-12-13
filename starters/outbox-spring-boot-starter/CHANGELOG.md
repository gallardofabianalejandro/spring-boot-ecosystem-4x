# Changelog

## [2.14.0] - 2026-12-13

### Added
- `OutboxRecorder`, `OutboxRelay` (SKIP LOCKED, backoff exponencial, FAILED tras max-attempts), `OutboxRelayRunner` (SmartLifecycle), `OutboxSink`, limpieza de SENT y `traceparent`.
- Script `db/outbox/outbox_events.sql`.
