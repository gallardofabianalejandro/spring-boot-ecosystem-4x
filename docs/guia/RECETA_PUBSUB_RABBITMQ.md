# Receta: publicar/suscribir con RabbitMQ (fanout, una cola por suscriptor, cola de muertos)

Un productor publica un evento una vez; cada suscriptor recibe su copia en una cola durable propia, con cola de muertos y consumo idempotente.

```
orders.events (fanout) --> orders.events.billing    (durable) --x--> orders.events.billing.dlq
                       --> orders.events.shipping   (durable) --x--> orders.events.shipping.dlq
```

## 1. Productor: el outbox publica al exchange
Capacidades `persistence`, `outbox` y `rabbitmq`. El destino del `EventSpec` es el exchange; la routing key se ignora en un fanout.
```java
static final EventSpec<OrderPlaced> ORDER_PLACED =
        EventSpec.of("orders.events", "com.acme.order.placed.v1", OrderPlaced::orderId);

@Transactional
void place(Order order) {
    orders.save(order);
    events.publish(ORDER_PLACED, new OrderPlaced(order.id(), order.user()));   // OutboxEvents
}
```
```yaml
app.infra.jms.rabbit.enabled: true
app.infra.jms.rabbit.outbox.enabled: true
spring.rabbitmq:
  publisher-confirm-type: correlated
  publisher-returns: true
  template.mandatory: true
```
Sin ningun suscriptor el exchange no tiene binding: con confirms y `mandatory` el sink falla y el relay deja el evento pendiente en vez de perderlo en silencio.

## 2. Topologia: la declara cada suscriptor
Cada servicio suscriptor declara el exchange (idempotente) y su propia cola con su cola de muertos.
```java
@Configuration
class BillingTopologyConfig {

    @Bean
    FanoutExchange ordersEvents() {
        return new FanoutExchange("orders.events", true, false);
    }

    @Bean
    DirectExchange billingDlx() {
        return new DirectExchange("orders.events.billing.dlx", true, false);
    }

    @Bean
    Queue billingQueue() {
        return QueueBuilder.durable("orders.events.billing")
                .deadLetterExchange("orders.events.billing.dlx")
                .deadLetterRoutingKey("dead")
                .build();
    }

    @Bean
    Queue billingDlq() {
        return QueueBuilder.durable("orders.events.billing.dlq").build();
    }

    @Bean
    Binding billingBinding() {
        return BindingBuilder.bind(billingQueue()).to(ordersEvents());
    }

    @Bean
    Binding billingDlqBinding() {
        return BindingBuilder.bind(billingDlq()).to(billingDlx()).with("dead");
    }
}
```
- Una cola por suscriptor: si dos servicios compartieran cola, se repartirian los mensajes en vez de recibir cada uno el suyo.
- Durable (cola y exchange) y mensajes persistentes (el sink ya publica con `PERSISTENT`): sobreviven a un reinicio del broker.

## 3. Consumidor: reintentos, cola de muertos e Inbox
```yaml
spring.rabbitmq.listener.simple:
  default-requeue-rejected: false      # agotados los reintentos, el mensaje va a la cola de muertos
  retry:
    enabled: true
    max-attempts: 4
    initial-interval: 1s
    multiplier: 2
```
```java
@Component
class BillingListener {

    private final InboxExecutor inbox;
    private final BillOrder billOrder;           // caso de uso

    // constructor omitido

    @RabbitListener(queues = "orders.events.billing")
    void onOrderPlaced(OrderPlaced event, @Header(AmqpHeaders.MESSAGE_ID) String messageId) {
        inbox.process(new InboxExecutor.EventKey("billing", "orders.events", messageId),
                () -> billOrder.run(event));
    }
}
```
- El payload llega como `OrderPlaced` si hay un `MessageConverter` JSON declarado como bean.
- `messageId` es el id del evento del outbox: estable ante reentregas, asi que el Inbox deduplica.
- Un error de negocio reintenta y, agotados los intentos, termina en `orders.events.billing.dlq`. Un payload que no se puede leer no tiene arreglo reintentando: lanzar `AmqpRejectAndDontRequeueException` lo manda directo a la cola de muertos.
- Sin PostgreSQL en el consumidor, usar `IdempotentRabbitMessageSupport.shouldProcess(store, queue, messageId)` con un `IdempotencyStore` (la marca no es transaccional con el efecto: si el proceso cae entre ambos, el mensaje no se reprocesa hasta que venza el TTL de la marca).

## 4. Operar y probar
- Reprocesar la cola de muertos es una decision humana: mover los mensajes de vuelta a la cola principal (shovel o consola) una vez corregida la causa; el Inbox evita duplicar los que ya se aplicaron.
- Test con el broker real (`rabbitmq:3-management-alpine`, ya en `TestcontainersConfig` del archetype): publicar y verificar que cada cola recibe una copia; hacer fallar el consumidor y verificar que el mensaje llega a `.dlq`.
