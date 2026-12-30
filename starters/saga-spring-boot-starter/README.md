# saga-spring-boot-starter

Saga orquestada y embebida: una maquina de estados persistida en PostgreSQL que ejecuta pasos, compensa en orden inverso, espera senales y reintenta. Sin infraestructura nueva (ADR-018, SDD-016).

## Uso
```java
record Checkout(String orderId, String paymentId, boolean reserved) {}

@Bean
SagaDefinition<Checkout> checkoutSaga(Stock stock, Payments payments, Orders orders) {
    return SagaDefinition.named("checkout", Checkout.class)
        .step("reserve-stock", c -> { stock.reserve(c.data().orderId(), c.idempotencyKey()); return c.data(); },
                               c -> stock.release(c.data().orderId(), c.idempotencyKey()))
        .awaits("payment-confirmed", Duration.ofMinutes(15), c -> payments.cancel(c.data().paymentId()))
        .pivot("confirm-order", c -> { orders.confirm(c.data().orderId()); return c.data(); })
        .retryable("notify", c -> { /* correo */ return c.data(); })
        .build();
}

UUID id = orchestrator.start(def, orderId, new Checkout(orderId, null, false));   // idempotente por businessKey
orchestrator.signal(id, "payment-confirmed", (Checkout d) -> d);                   // por ejemplo desde el webhook del PSP
```

## Reglas
- `SagaStepFailedException` = fallo de negocio: compensa los pasos previos en orden inverso. Cualquier otra excepcion es transitoria: reintenta con backoff y, agotados los intentos, compensa.
- **Resultado incierto**: si se agotan los intentos, vence el plazo de un `awaits` o se cancela un paso que ya se intento, **tambien se compensa ese paso**, porque pudo haber hecho su efecto (un timeout no dice si el cobro se hizo). Por eso toda compensacion debe tolerar que no haya nada que deshacer. El pivote no se compensa: debe ser local o poder consultarse.
- **Pivote**: primer paso cuyo exito no se deshace. Antes se compensa; despues solo `retryable`, y si agota intentos la saga queda `FAILED` (`orchestrator.stuck()`, `resume(id)`).
- `awaits`: la saga queda `WAITING` hasta la senal o hasta el plazo (entonces compensa). Senal duplicada o tardia: ignorada. **Senal temprana**: si llega cuando la saga todavia esta en un paso anterior (por ejemplo el webhook del pago mientras se reintenta la reserva), se registra y su `update` se aplica ya a los datos; al llegar al `awaits` la saga lo cruza sin esperar. El `update` no debe depender de lo que escriban los pasos intermedios, y esos pasos deben conservar el dato (devolver `c.data()` con sus cambios, sin reconstruirlo). Una segunda senal temprana al mismo paso devuelve `false`.
- Los pasos y compensaciones **deben ser idempotentes**: un trabajador caido hace que otro re-ejecute el paso. Usar `SagaContext.idempotencyKey()` (`sagaId:paso`) hacia el servicio o proveedor.
- No reordenar pasos de una definicion con sagas en vuelo; para eso (o para flujos de dias con versionado) usar un motor durable detras del mismo contrato.

## Sin doble escritura (saga + outbox)

Guardar en la base y publicar al broker no se pueden hacer juntos: el evento va al outbox y el relay lo entrega despues.

- **Al arrancar**: llama a `start` dentro de la transaccion que guarda tu entidad; la saga se une a ella.
- **Dentro de un paso o compensacion**: `c.onCommit(...)` corre en la misma transaccion que guarda el avance de la saga. No corre si el paso falla ni si otro trabajador la retomo; si falla, el paso se reintenta.

```java
.step("reserve-stock", c -> {
    stock.reserve(c.data().orderId(), c.idempotencyKey());
    c.onCommit(() -> events.publish(STOCK_RESERVED, new StockReserved(c.data().orderId())));
    return c.data();
}, c -> stock.release(c.data().orderId()))
```

`events` es `OutboxEvents` del starter `outbox`. La saga no depende de el: `onCommit` sirve para cualquier escritura en la misma base.

## Configuracion (`app.infra.saga.*`)
El `lease` se renueva mientras el paso corre; un paso colgado lo retiene, asi que las llamadas externas necesitan timeout.

`enabled` (true), `poll-interval` (500ms), `batch-size` (10), `lease` (30s), `max-attempts` (5), `initial-backoff` (1s), `max-backoff` (1m), `retention` (30d; `0` no borra nunca), `purge-interval` (1h), `purge-batch-size` (500), `max-stuck` (5). Tablas: `db/saga/saga_tables.sql`.

## Operacion
- **Metricas** (con Micrometer): timer `saga.step` por `type`, `step`, `kind` (`EXECUTE`/`COMPENSATE`) y `outcome` (`OK`/`RETRY`/`FAILED`); gauge `saga.instances` por `status`. Alertar sobre `saga.instances{status="FAILED"} > 0`: son las sagas que esperan a una persona.
- **Health** (con actuator): `saga` informa `stuck` (sagas `FAILED`) y pasa a `DOWN` por encima de `max-stuck`. No entra en los grupos de liveness ni readiness: una saga atascada pide a una persona, no reiniciar el pod.
- **Cancelar**: `orchestrator.cancel(id)` compensa en orden inverso (incluida la compensacion del paso de espera) una saga `WAITING`, o `RUNNING` sin un paso en curso, que todavia no cruzo el pivote. Devuelve `false` si ya termino, si paso el pivote, si compensa, si esta `FAILED` (para eso `resume`) o si un trabajador la esta ejecutando.
- **Limpieza**: el runner borra cada `purge-interval` las sagas `COMPLETED` y `COMPENSATED` con mas de `retention` sin cambios, junto con su log, de a `purge-batch-size`. Las que estan en curso o `FAILED` nunca se borran. Tambien se puede invocar `orchestrator.purge(duracion, limite)`.
- `orchestrator.countByStatus()` devuelve el conteo por estado.
