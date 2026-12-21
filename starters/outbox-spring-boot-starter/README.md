# outbox-spring-boot-starter

Outbox transaccional neutral al broker (ADR-017, SDD-015). El servicio guarda el evento **en la misma transaccion** que su cambio de negocio; un relay lo entrega al broker despues, con reintentos. Entrega at-least-once: los consumidores deduplican por `ce_id`.

## Uso
1. Copiar `db/outbox/outbox_events.sql` (esta en el jar) a una migracion de Flyway del servicio.
2. Escribir dentro de la transaccion: `outboxRecorder.record(OutboxMessage.of("orders.placed.v1", orderId, "com.eshop.order.placed.v1", json))`. Sin transaccion activa lanza `IllegalStateException`.
3. Un `OutboxSink` por broker. Kafka: `app.infra.kafka.outbox.enabled=true` en `kafka-spring-boot-starter`. Sin sink no arranca el relay.

## Properties (`app.infra.outbox`)
| Property | Default | Descripcion |
|---|---|---|
| enabled | true | Activa el starter |
| table-name | outbox_events | Tabla |
| poll-interval | 500ms | Cada cuanto busca pendientes |
| batch-size | 50 | Mensajes por lote |
| max-attempts | 8 | Intentos antes de FAILED |
| initial-backoff / max-backoff | 1s / 5m | Espera exponencial entre intentos |
| retention | 7d | Cuanto se guardan los SENT |

## Garantias y limites
- Varias instancias pueden correr el relay: `FOR UPDATE SKIP LOCKED` evita doble toma.
- No se garantiza orden entre instancias; solo que cada mensaje sale al menos una vez.
- Tampoco con una sola instancia si un envio falla: el mensaje espera su backoff y los siguientes, incluso de la misma clave, pueden salir antes.
- Con saga, publicar desde `SagaContext.onCommit` (starter `saga`) evita la doble escritura.
- Con micrometer-tracing en el classpath el `traceparent` se guarda y el sink lo reenvia.
- Los mensajes FAILED quedan en la tabla para revisarlos; no se borran solos.
