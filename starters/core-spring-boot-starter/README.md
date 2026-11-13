# core-spring-boot-starter

Piso del ecosistema `spring-boot-ecosystem-4x`. Todo microservicio generado por
`microservice-hexagonal-archetype` lo trae por defecto.

## Qué expone

| Bean | Condición | Reemplazable |
|---|---|---|
| `MdcCorrelationIdFilter` (via `FilterRegistrationBean`) | `@ConditionalOnWebApplication` + `jakarta.servlet.Filter` en classpath | sí, `@ConditionalOnMissingBean` |
| `IdempotencyStore` (default: `InMemoryIdempotencyStore`) | siempre | sí — `redis-spring-boot-starter` y `persistence-spring-boot-starter` aportan implementaciones distribuidas |
| `GracefulShutdownLifecycle` | siempre | sí |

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
