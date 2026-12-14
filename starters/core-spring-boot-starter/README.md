# core-spring-boot-starter

Piso del ecosistema `spring-boot-ecosystem-4x`. Todo microservicio generado por
`microservice-hexagonal-archetype` lo trae por defecto.

## Qué expone

| Bean | Condición | Reemplazable |
|---|---|---|
| `MdcCorrelationIdFilter` (via `FilterRegistrationBean`) | `@ConditionalOnWebApplication` + `jakarta.servlet.Filter` en classpath | sí, `@ConditionalOnMissingBean` |
| `IdempotencyStore` (default: `InMemoryIdempotencyStore`) | siempre | sí — `redis-spring-boot-starter` y `persistence-spring-boot-starter` aportan implementaciones distribuidas |
| `GracefulShutdownLifecycle` | siempre | sí |
| `IdempotentAspect` (`@Idempotent`) | app servlet + `IdempotentExecutor` + spring-web, AOP (`spring-boot-starter-aspectj`) y Jackson 3 en el classpath | sí, `@ConditionalOnMissingBean` |

Utilidades sin bean: `IdempotencyKeyGenerator.of(String...)` (SHA-256 determinístico
sobre los inputs — nunca UUID random) y `AppConstants`.

## Convención de MDC (`AppConstants.Mdc`)

Única fuente de los nombres de clave de MDC del ecosistema. Nadie inventa claves propias:
si falta una, se agrega acá.

| Constante | Clave | La puebla |
|---|---|---|
| `CORRELATION_ID` | `correlationId` | `MdcCorrelationIdFilter` (HTTP) y las clases base de listener de kafka/pubsub |
| `REQUEST_PATH` / `REQUEST_METHOD` | `path` / `method` | `MdcCorrelationIdFilter` |
| `TENANT_ID` | `tenantId` | contexto multi-tenant |
| `MESSAGE_ID` | `messageId` | listeners de mensajería (`messageId` de Pub/Sub, `topic-partition-offset` en Kafka) |
| `MESSAGING_SOURCE` | `messagingSource` | listeners de mensajería (topic o subscription) |
| `IDEMPOTENCY_KEY` | `idempotencyKey` | listeners de mensajería (clave usada contra el `IdempotencyStore`) |

En todos los casos el contexto de MDC previo se restaura al salir, nunca `MDC.clear()`.

## Properties (`app.infra.core.*`)

| Property | Tipo | Default | Descripción |
|---|---|---|---|
| `app.infra.core.enabled` | boolean | `true` | Apaga todo el starter |
| `app.infra.core.mdc.enabled` | boolean | `true` | Filtro de correlation-id |
| `app.infra.core.idempotency.enabled` | boolean | `true` | Bean `IdempotencyStore` default |
| `app.infra.core.idempotency.default-ttl` | Duration | `10m` | TTL de una clave "en curso" |
| `app.infra.core.shutdown.enabled` | boolean | `true` | `GracefulShutdownLifecycle` |
| `app.infra.idempotency.web.enabled` | boolean | `true` | Aspecto de `@Idempotent` |
| `app.infra.idempotency.web.header` | String | `Idempotency-Key` | Header con la clave |

## Por qué reemplaza código existente

- `MdcCorrelationIdFilter` consolida los `MDCLoggingFilter` idénticos de
  `reconciliation_reporting_svc` y `TheOneReconcilliator` (mismo javadoc, mismo
  regex de sanitizado). A diferencia de ambos originales, restaura el contexto
  de MDC previo en el `finally` en vez de `MDC.clear()`.
- `IdempotencyStore` formaliza como puerto lo que hoy cada proceso de
  reconciliación resuelve a mano con columnas de estado en BigQuery.

## Uso en un consumidor

```xml
<dependency>
    <groupId>com.nacionservicios.emv</groupId>
    <artifactId>core-spring-boot-starter</artifactId>
</dependency>
```

(la versión la resuelve `platform-bom`, nunca se pinnea a mano).

## PageResponse
`com.nacionservicios.emv.core.paging.PageResponse<T>`: pagina con metadatos (`content`, `page` desde 0, `size`, `totalElements`, `totalPages`, `first`, `last`). `PageResponse.of(...)` y `map(...)`. Con Spring Data usar `PageResponses.from(page)` del persistence starter.

## @Idempotent en controladores

El consumidor agrega `spring-boot-starter-webmvc`, `spring-boot-starter-aspectj` y Jackson 3 (los trae un servicio web normal). Con el store JDBC de `persistence-spring-boot-starter` la clave sobrevive a reinicios y a varias replicas.

```java
@PostMapping("/orders")
@Idempotent
ResponseEntity<Order> create(@RequestBody CreateOrder request) {
    return ResponseEntity.created(location).body(service.create(request));
}
```

- Primer pedido con la clave: ejecuta y guarda status, cuerpo y headers `Location`/`ETag`. Reintento con la misma clave y mismo contenido: devuelve lo guardado sin ejecutar el metodo.
- La huella sale de clase+metodo, usuario autenticado (si hay) y los argumentos `@RequestBody`, `@PathVariable` y `@RequestParam`.
- Misma clave con otro contenido: `IdempotencyConflictException` (422 `IDEMPOTENCY_KEY_REUSED`). Misma clave en curso: `RequestInProgressException` (409 con `Retry-After`). Ambas las mapea `error-handling-spring-boot-starter`.
- Sin header: 400 `IDEMPOTENCY_KEY_MISSING`; con `@Idempotent(required = false)` ejecuta normal.
- Si el metodo lanza una excepcion no se guarda nada y la clave se libera.
- Un retorno que no sea `ResponseEntity` repite el cuerpo; el status lo vuelve a poner `@ResponseStatus`. Los tipos genericos del cuerpo se resuelven desde la firma del metodo.
