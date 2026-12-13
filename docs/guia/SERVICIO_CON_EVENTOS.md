# Servicio con eventos en 10 minutos

Productor (outbox) y consumidor idempotente, igual con Kafka, RabbitMQ o Pub/Sub.

## 1. Generar
`capabilities: persistence, outbox, kafka` (o `rabbitmq` / `pubsub`). Trae la tabla `outbox_events` (Flyway), la propiedad del sink y un test contra el broker real.

## 2. Publicar un evento (misma transaccion que el negocio)
```java
record OrderPlaced(String orderId, String user) {}

static final EventSpec<OrderPlaced> ORDER_PLACED =
        EventSpec.of("orders.placed.v1", "com.acme.order.placed.v1", OrderPlaced::orderId);

@Transactional
void place(Order order) {
    orders.save(order);
    events.publish(ORDER_PLACED, new OrderPlaced(order.id(), order.user()));   // OutboxEvents
}
```
- El outbox exige transaccion activa: si el commit falla, no sale el evento.
- `eventId` es determinista (tipo + clave): reintentar la operacion no genera un evento nuevo.
- Entrega at-least-once: el consumidor debe deduplicar.

## 3. Consumir (Kafka)
```java
@Component
class OrderPlacedListener extends AbstractJsonKafkaListener<OrderPlaced> {
    OrderPlacedListener(IdempotencyStore store, JsonMapper json, UseCase useCase) { super(store, json); ... }
    @Override protected Class<OrderPlaced> payloadType() { return OrderPlaced.class; }
    @Override protected void handle(OrderPlaced e, ConsumerRecord<?, ?> r) { useCase.run(e); }
    @KafkaListener(topics = "orders.placed.v1", groupId = "${spring.application.name}")
    public void listen(ConsumerRecord<String, String> r) { onMessage(r); }
}
```
- Deduplica por `ce_id` (Kafka y Pub/Sub). JSON invalido -> dead-letter sin reintentos; error de negocio -> 4 reintentos y dead-letter.
- Idempotencia durable: `app.infra.persistence.idempotency.enabled=true` y tabla `idempotency_keys`.

## 4. Probar
- Productor: `@Transactional` + `JdbcTemplate` cuenta filas de `outbox_events` (con `app.infra.kafka.outbox.enabled=false` en tests sin broker).
- Con broker real: `KafkaTestSupport.consumerFor(...)` y `awaitRecords(consumer, n, timeout)`.

## 5. Cambiar de broker
Se cambia la capacidad y la propiedad del sink (`app.infra.kafka|jms.rabbit|pubsub.outbox.enabled`); el codigo de publicacion no cambia. El consumidor si es propio de cada broker (ack/dead-letter difieren, ADR-001).
