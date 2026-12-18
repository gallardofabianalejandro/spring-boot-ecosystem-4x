# Receta: read model alimentado por eventos (Inbox + ReadModelRepository)

Una vista denormalizada para leer sin joins, mantenida por los eventos del dueno del dato. Aguanta duplicados y desorden: el Inbox evita repetir el efecto y la version evita pisar un estado mas nuevo.

## 1. Dependencias y propiedades
- `persistence` (Inbox, requiere PostgreSQL) y `mongo` (adaptador del read model); el broker de los eventos (`kafka`, `rabbitmq` o `pubsub`).
- `app.infra.persistence.inbox.enabled=true` y la tabla `inbox` (el starter trae el SQL en `db/inbox/inbox.sql`: copiarlo a una migracion Flyway).

## 2. El read model
```java
record OrderView(String orderId, String customerId, String status, long version) {}

@Bean
ReadModelRepository<OrderView> orderViews(MongoTemplate template) {
    return new MongoReadModelRepository<>(template, OrderView.class);
}
```

## 3. El consumidor
El evento trae un `version` creciente por entidad (por ejemplo el contador del agregado). El ACK al broker va despues de que `process` retorna.
```java
@Component
class OrderProjection {

    private final InboxExecutor inbox;
    private final ReadModelRepository<OrderView> views;

    // constructor omitido

    void on(String eventId, OrderChanged event) {
        inbox.process(new InboxExecutor.EventKey("order-view", "orders", eventId),
                () -> views.upsertIfNewer(event.orderId(), event.version(),
                        new OrderView(event.orderId(), event.customerId(), event.status(), event.version())));
    }
}
```
- `EventKey(consumer, source, eventId)`: dos proyecciones del mismo evento usan consumidores distintos y progresan cada una.
- `process` devuelve `false` si el evento ya estaba marcado (duplicado: no hace nada) y relanza lo que lance el efecto, para que el broker reentregue.
- `upsertIfNewer` devuelve `false` si la version recibida no es mayor a la guardada: un evento viejo que llega tarde se ignora.

## 4. Por que las dos protecciones
La marca del Inbox vive en PostgreSQL y el documento en Mongo: no comparten transaccion. Si Mongo escribe y el commit del Inbox falla, el broker reentrega y `upsertIfNewer` ignora la misma version. Si el efecto falla, no queda marca y la reentrega lo reintenta. Con un read model en la misma base PostgreSQL, el Inbox basta por si solo.

## 5. Operar
- `inbox.purgeOlderThan(Duration)` en un job periodico, con una retencion mayor al maximo de reentrega del broker.
- La vista es reconstruible: repetir la proyeccion con versiones crecientes (o vaciar la coleccion y reprocesar los eventos).
- Mostrar `version` en la API: es consistencia eventual.

## 6. Probar
- Con el `MongoReadModelRepository` real (Testcontainers): aplicar version 2 y luego 1 y verificar que queda la 2.
- Entregar el mismo `eventId` dos veces y verificar que el efecto corre una sola vez.
