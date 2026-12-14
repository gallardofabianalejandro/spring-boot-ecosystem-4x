# Changelog

## [Unreleased]

### Changed
- `OutboxAutoConfiguration` deja de nombrar las autoconfiguraciones de Kafka, Rabbit y Pub/Sub en `afterName`; cada broker se ordena con `beforeName` hacia el outbox.

## [2.15.1] - 2026-12-13

### Fixed
- `OutboxEvents` no se creaba en la aplicacion: la autoconfiguracion corria antes que la de Jackson de Boot y no veia el `JsonMapper`.

## [2.15.0] - 2026-12-13

### Added
- `OutboxEvents.publish(EventSpec<T>, evento)`: publicador tipado; `EventSpec` declara destino, tipo CloudEvents, clave y eventId (determinista por defecto). `PayloadSerializer` por defecto con el `JsonMapper` de Boot.
- `CloudEvents`: constantes y atributos comunes que usan los tres sinks.

### Changed
- `OutboxRelay` corta el lote ante el primer fallo del broker (no espera el timeout de cada mensaje con la transaccion abierta).

## [2.14.0] - 2026-12-13

### Added
- `OutboxRecorder`, `OutboxRelay` (SKIP LOCKED, backoff exponencial, FAILED tras max-attempts), `OutboxRelayRunner` (SmartLifecycle), `OutboxSink`, limpieza de SENT y `traceparent`.
- Script `db/outbox/outbox_events.sql`.
