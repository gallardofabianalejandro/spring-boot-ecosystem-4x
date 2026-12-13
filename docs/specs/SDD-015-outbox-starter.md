# SDD-015 — Starter `outbox` (outbox transaccional neutral al broker)

**Estado:** aprobado para implementar (ADR-017, 2026-12-13). Primera entrega: nucleo + sinks de Kafka; RabbitMQ y Pub/Sub en entregas siguientes.

## Problema
Un servicio que cambia su base y publica un evento no puede hacer las dos cosas de forma atomica: si publica antes del commit puede enviar algo que despues se revierte, si publica despues puede perder el evento. El ecosistema no tiene outbox (`app.infra.kafka.outbox` esta reservado y vacio).

## Alcance
- Starter `outbox-spring-boot-starter` (Spring JDBC, sin JPA), inerte sin `JdbcTemplate`/`DataSource`.
- `OutboxRecorder.record(OutboxMessage)`: inserta en `outbox_events` dentro de la transaccion del llamador; **falla si no hay transaccion activa**.
- `OutboxRelay`: lee lotes `PENDING` vencidos con `FOR UPDATE SKIP LOCKED`, entrega cada uno al `OutboxSink`, marca `SENT` o reprograma con backoff exponencial; tras `max-attempts` queda `FAILED`. Varias instancias no se pisan.
- `OutboxSink`: puerto `send(OutboxMessage)`; si lanza, el mensaje se reintenta. Una implementacion por broker en su starter (Kafka primero).
- Limpieza de `SENT` mas viejos que `retention`.
- Ciclo de vida: `SmartLifecycle` con apagado ordenado (termina el lote en curso, no toma otro).
- `traceparent` se guarda al registrar (de la traza actual si existe) para que el sink lo reenvie.

## Fuera de alcance
Orden estricto por clave entre instancias (no se garantiza; los consumidores deduplican por `eventId` y toleran desorden entre claves distintas), exactly-once extremo a extremo, saga, inbox del consumidor (ya existe `ce_id`).

## Contrato
Tabla `outbox_events`: `id` (UUID = eventId), `destination`, `message_key`, `event_type`, `payload` (TEXT JSON), `headers` (JSON TEXT), `traceparent`, `status` (PENDING|SENT|FAILED), `attempts`, `next_attempt_at`, `created_at`, `sent_at`, `last_error`. Indice parcial por `next_attempt_at` donde `status='PENDING'`. El SQL va como recurso `db/outbox/outbox_events.sql` para que el servicio lo copie a su migracion de Flyway.

Propiedades `app.infra.outbox.*`: `enabled` (true), `poll-interval` (500ms), `batch-size` (50), `max-attempts` (8), `initial-backoff` (1s), `max-backoff` (5min), `retention` (7d), `table-name` (outbox_events).

## Criterios de aceptacion (tests, PostgreSQL real)
1. record_whenNoTransaction_thenFails.
2. record_whenTransactionCommits_thenRelayDeliversOnceAndMarksSent.
3. record_whenTransactionRollsBack_thenNothingIsDelivered.
4. relay_whenSinkFails_thenRetriesWithBackoffAndEventuallyDelivers.
5. relay_whenAttemptsExhausted_thenMarksFailed.
6. relay_whenTwoInstancesPollConcurrently_thenEachMessageIsDeliveredOnce (SKIP LOCKED).
7. cleanup_whenSentOlderThanRetention_thenDeleted y no toca PENDING/FAILED.
8. autoconfiguracion: beans presentes, ausentes con `enabled=false`, respeta bean propio, inerte sin DataSource.
9. start/stop: el relay deja de tomar lotes al detenerse.

## Decisiones
- Polling con SKIP LOCKED en vez de LISTEN/NOTIFY o CDC: portable, sin infraestructura extra, latencia = `poll-interval`.
- Entrega at-least-once; el sink que envia y falla antes de marcar `SENT` produce duplicado, absorbido por el dedupe de consumidores (`ce_id` = `id`).
- El relay marca dentro de la misma transaccion que bloquea el lote, asi un caido deja las filas libres al soltar el lock.
