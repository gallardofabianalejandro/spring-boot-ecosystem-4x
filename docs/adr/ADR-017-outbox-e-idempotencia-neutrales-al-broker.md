# ADR-017 — Outbox transaccional e idempotencia, neutrales al broker

**Estado:** aceptada (2026-12-13), tras el spike con Spring Modulith 2.2.0 y Kafka real.

**Contexto.** `app.infra.kafka.outbox.enabled` esta reservado y no implementa nada; ADR-012 supone que clave, pedido y borrado van en una transaccion, y no es asi; el store en memoria del core le gana al JDBC en la autoconfiguracion; el listener idempotente de Kafka deduplicaba por offset y no por evento (desde 2.11.0 usa `ce_id`).

**Spike (Modulith `@Externalized` + registro JDBC, Boot 4.2, Kafka KRaft en Testcontainers).** Pasaron los tres escenarios: entrega con clave y cabeceras `ce_*` y registro completado; rollback sin envio ni registro; broker caido deja la publicacion incompleta y `resubmitIncompletePublications` la entrega una sola vez. Limites que pesan para este ecosistema: sin relay con `FOR UPDATE SKIP LOCKED` (`republish-outstanding-events-on-restart` no sirve con varias instancias), sin `traceparent` propio, solo Kafka/AMQP/JMS (no Pub/Sub), el serializador de valor por defecto es `ByteArraySerializer`, y el registro guarda el evento por tipo y por listener, no como mensaje neutro.

**Decision.**
1. Outbox propio, no el registro de Modulith. Starter `outbox`: tabla `outbox_events` con Flyway provisto, `OutboxRecorder` que escribe en la transaccion del servicio, relay por polling con `FOR UPDATE SKIP LOCKED`, columna `traceparent`, estados (pendiente, enviado, fallido) y limpieza. Se descarta construir el relay sobre la tabla de Modulith porque dependeria de su esquema interno.
2. Un `OutboxSink` por broker en los starters `kafka`, `jms`/rabbitmq y `pubsub`; sin interfaz de broker comun mas alla de eso (ADR-001: sin simetria falsa). El mensaje sale como CloudEvents 1.0 (binario en Kafka con `ce_*`) con `type` versionado.
3. Idempotencia: el `IdempotencyStore` JDBC gana siempre sobre el de memoria (que queda para tests) y guarda clave + huella + resultado + estado (en curso/completada). Los consumidores deduplican por `eventId`/`ce_id` dentro de la misma transaccion que el efecto.
4. Se implementa la propiedad `kafka.outbox` moviendola al starter `outbox` (broker elegible); la reservada se quita.
5. El archetype ofrece broker (kafka | rabbitmq | pubsub) + outbox como capacidades.

**Consecuencias.** Un servicio nuevo con broker + outbox se genera listo; el checkout con `OrderPlaced` y la saga de pagos y stock reutilizan lo mismo. Costo: se mantiene un relay propio (poco codigo, pero con tests de concurrencia y de caida del broker). El spike queda como referencia de que el camino con Modulith era viable para un solo broker y una sola instancia.
