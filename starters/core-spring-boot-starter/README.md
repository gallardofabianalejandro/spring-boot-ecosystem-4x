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
