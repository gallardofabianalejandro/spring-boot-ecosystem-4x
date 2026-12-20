# Receta: CQRS y Event Sourcing

Son dos decisiones separadas; se puede usar una sin la otra.

## Elegir
| Necesidad | Que usar |
|---|---|
| CRUD normal | Nada de esto |
| Las consultas necesitan otra forma que las escrituras | CQRS: proyeccion aparte ([RECETA_READ_MODEL_POR_EVENTOS.md](RECETA_READ_MODEL_POR_EVENTOS.md)) |
| Hace falta el historial completo y auditable | `eventsourcing` |
| Ambas | `eventsourcing` + `outbox` + proyeccion |

## Flujo completo
```
comando -> caso de uso -> rehydrate -> regla de dominio -> append + outbox (una transaccion)
                                                              |
                                              relay -> broker -> Inbox -> proyeccion <- consulta
```

## Comando
```java
@Transactional
public void confirm(UUID orderId) {
    var stream = "order-" + orderId;
    var order = events.rehydrate(stream, Order.empty(), Order::apply);
    order.state().requireOpen();
    long version = events.append(stream, order.version(), List.of(new OrderConfirmed(orderId)));
    outbox.publish(ORDER_CONFIRMED, new OrderConfirmedMessage(orderId, version));
}
```
- `Order` es un record del dominio con `apply(Object)`: sin Spring ni JDBC.
- La `version` viaja en el mensaje para que la proyeccion use `upsertIfNewer`.

## Consulta
Lee solo la proyeccion. Es consistente al final: justo despues del comando puede mostrar el estado anterior. Si la pantalla no lo tolera, responder el comando con el estado nuevo o no separar.

## Reconstruir una proyeccion
Recorrer `readAll(posicion, lote)` desde 0 con los escritores detenidos, o repetir la pasada y aplicar con `upsertIfNewer`.

## Errores comunes
- Publicar el evento interno tal cual a otros servicios: ata su contrato a tu historial.
- Editar eventos guardados para "corregir": se agrega un evento de correccion.
