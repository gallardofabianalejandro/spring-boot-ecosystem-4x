# eventsourcing-spring-boot-starter

Almacen de eventos append-only en PostgreSQL. Sirve cuando el historial **es** el dato (auditoria, saber como se llego a un estado). Para un CRUD no hace falta.

## Uso
1. Copiar `db/eventsourcing/event_store.sql` a una migracion de Flyway.
2. Declarar un bean `EventType` por evento, con nombre versionado.
3. Rehidratar, decidir y agregar con la version leida.

```java
@Bean
EventType<ItemAdded> itemAdded() {
    return new EventType<>("order.item-added.v1", ItemAdded.class);
}

@Transactional
public void addItem(UUID orderId, String sku, int quantity) {
    var order = events.rehydrate("order-" + orderId, Order.empty(), Order::apply);
    order.state().requireOpen();
    events.append("order-" + orderId, order.version(), List.of(new ItemAdded(sku, quantity)));
}
```

- `ConcurrentAppendException` (una `OptimisticLockingFailureException`): otro escritor gano; releer y decidir de nuevo.
- `append` se une a la transaccion del servicio: en la misma se puede publicar con `outbox` o actualizar una proyeccion.
- `readAll` es para reconstruir proyecciones con los escritores detenidos, o repetible con `upsertIfNewer`. No es una suscripcion en vivo.
- Un evento guardado no se edita ni se borra. Si cambia su forma, se agrega `...v2` y se sigue leyendo `v1`.

## No incluye
Snapshots, borrado de datos personales ni particionado. Revisar cuando un stream tenga tantos eventos que rehidratar se note al medirlo.

| Propiedad | Default | Que hace |
|---|---|---|
| `app.infra.eventsourcing.enabled` | `true` | Activa el `EventStore` |
