# ADR-017 — Outbox transaccional e idempotencia, neutrales al broker

**Estado:** propuesta (2026-12-13); se confirma tras un spike de un día con Spring Modulith (event publication registry).

**Contexto.** `app.infra.kafka.outbox.enabled` está reservado y no implementa nada; ADR-012 supone que clave, pedido y borrado van en una transacción, y no es así; el store en memoria del core le gana al JDBC en la autoconfiguración; el listener idempotente de Kafka deduplica por offset y no por evento.

**Decisión.**
1. Starter `outbox` (o capacidad de `persistence`): tabla `outbox_events` con Flyway provisto, `OutboxRecorder` para escribir en la transacción del servicio, relay por polling con `FOR UPDATE SKIP LOCKED`, columna `traceparent` para no cortar la traza, estados y limpieza. Un `OutboxSink` por broker, implementado en los starters `kafka`, `jms`/rabbitmq y `pubsub`; sin interfaz de broker común más allá de eso (ADR-001: sin simetría falsa).
2. Si el spike muestra que el registro de Spring Modulith cubre at-least-once, republicado y limpieza sin imponer estructura de módulos, se adopta en lugar de la tabla propia y el starter aporta solo configuración y mapeo a CloudEvents.
3. Idempotencia: `IdempotencyStore` JDBC gana siempre sobre el de memoria (que queda para tests) y guarda clave + huella + resultado + estado (en curso/completada). Los consumidores deduplican por `eventId`/`ce_id` dentro de la misma transacción que el efecto.
4. Se quita o implementa la propiedad reservada `kafka.outbox`.

**Consecuencias.** Un servicio nuevo con broker + outbox se genera listo; el checkout con `OrderPlaced` y la saga de pagos reutilizan lo mismo.
