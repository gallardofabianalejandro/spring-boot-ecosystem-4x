# http-audit-spring-boot-starter

Port de `custom-http-audit-starter` (3.x, 3 modulos separados) a Boot 4 /
Java 25, consolidado en un unico modulo para este ecosistema. Filtro de
auditoria HTTP con logging estructurado y contexto MDC (`service`, `path`,
`method`).

## Que expone

| Bean | Condicion | Reemplazable |
|---|---|---|
| `FilterRegistrationBean<RequestAuditFilter>` | `@ConditionalOnWebApplication` + `RequestAuditFilter` en classpath | si, `@ConditionalOnMissingBean(RequestAuditFilter.class)` |

## Properties (`app.infra.httpaudit.*`)

| Property | Tipo | Default | Descripcion |
|---|---|---|---|
| `app.infra.httpaudit.enabled` | boolean | `true` | Apaga el filtro de auditoria |
| `app.infra.httpaudit.service-name` | String | `unknown` | Nombre de servicio en el MDC/log |
| `app.infra.httpaudit.include-headers` | boolean | `false` | Incluye `User-Agent` en el log |

## Fixes respecto del 3.x

- `@ConditionalOnMissingBean` agregado al bean del filtro (faltaba en el 3.x --
  un consumidor no podia reemplazarlo).
- `AuditProperties` migro de record con dos constructores extra + factory
  methods (simulando defaults) a `@DefaultValue` del binder.
- El template de log de `RequestAuditFilter` era un text block con un `\n`
  final que ensuciaba la salida -- ahora es un literal de una linea.
- Consolidacion de 3 modulos Maven (`core`/`autoconfigure`/raiz) en uno solo.

## Uso en un consumidor

```xml
<dependency>
    <groupId>com.nacionservicios.emv</groupId>
    <artifactId>http-audit-spring-boot-starter</artifactId>
</dependency>
```
