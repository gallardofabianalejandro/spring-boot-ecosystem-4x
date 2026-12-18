# Receta: BFF y composicion de lecturas sin N+1

Una pantalla necesita datos de varias fuentes (pedidos, clientes, envio). Se compone en el servicio con dos reglas: una consulta por fuente (nunca una por fila) y las fuentes independientes en paralelo con hilos virtuales.

## 1. Una consulta por ids, no una por fila
`ReadModelRepository.findByIds` (starter `core`; adaptador Mongo en `mongo`) trae varios documentos en una sola consulta; los ids inexistentes se omiten.

```java
List<OrderView> orders = orderViews.findByIds(orderIds);                       // 1 consulta
Set<String> customerIds = orders.stream().map(OrderView::customerId).collect(toSet());
Map<String, CustomerView> customers = customerViews.findByIds(customerIds)     // 1 consulta
        .stream().collect(toMap(CustomerView::id, Function.identity()));
```

## 2. Fuentes independientes en paralelo (hilos virtuales)
```java
@Configuration
class BffConfig {
    @Bean(destroyMethod = "close")
    ExecutorService bffExecutor() {
        return Executors.newVirtualThreadPerTaskExecutor();
    }
}

@Service
class OrderScreenService {

    private final ReadModelRepository<OrderView> orderViews;
    private final ReadModelRepository<CustomerView> customerViews;
    private final ShippingClient shipping;          // cliente @HttpExchange: puede fallar
    private final ExecutorService executor;

    // constructor omitido

    OrderScreen compose(Collection<String> orderIds) {
        List<OrderView> orders = orderViews.findByIds(orderIds);
        var customersF = CompletableFuture.supplyAsync(
                () -> customerViews.findByIds(orders.stream().map(OrderView::customerId).distinct().toList()), executor);
        var shippingF = CompletableFuture.supplyAsync(() -> shipping.statusOf(orderIds), executor)
                .orTimeout(2, TimeUnit.SECONDS);

        var degraded = new ArrayList<String>();
        Map<String, String> shippingByOrder = shippingF.exceptionally(e -> {
            degraded.add("shipping");                // la pantalla se muestra sin el estado de envio
            return Map.of();
        }).join();
        return new OrderScreen(orders, customersF.join(), shippingByOrder, degraded);
    }
}
```

## 3. Falla parcial: que es obligatorio y que es accesorio
- **Obligatorio** (pedidos, clientes del read model propio): si falla, falla la pantalla; `join()` propaga la excepcion y el manejo de errores del servicio responde.
- **Accesorio** (un servicio remoto): `exceptionally` con un valor vacio mas `orTimeout`; la respuesta lleva `degraded` para que el front lo muestre. No se reintenta dentro del request.
- `degraded` se escribe desde un solo hilo por fuente; si varias fuentes accesorias escriben a la vez, usar una lista concurrente o devolver un resultado por fuente.

## 4. Probar
- Un test que cuente las consultas: el doble de `ReadModelRepository` cuenta las llamadas a `findByIds` y se afirma 1 por fuente con 50 ids.
- Un test donde `ShippingClient` lanza: la respuesta trae datos y `degraded = ["shipping"]`.

Los read models se alimentan como en [Receta: read model por eventos](RECETA_READ_MODEL_POR_EVENTOS.md). Es consistencia eventual: mostrar la version o la hora de actualizacion.
