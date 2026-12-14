# graphql-spring-boot-starter

Piezas transversales para exponer GraphQL sobre Spring for GraphQL. Todo se apaga con `app.infra.graphql.enabled=false`.

## Que aporta
- **DomainExceptionResolver**: una excepcion de dominio sale con `extensions.code` igual al `code` del contrato REST (tabla unica `DomainErrorCatalog` del starter de errores). Cualquier otra, como error interno generico (`INTERNAL_SERVER_ERROR`) sin mensaje ni traza, con `extensions.correlationId`. Corre ultimo: un `@GraphQlExceptionHandler` propio tiene prioridad.
- **Limites de consulta**: `MaxQueryDepthInstrumentation` y `MaxQueryComplexityInstrumentation` (cada campo cuenta 1).
- **Produccion segura**: con perfil `production` o `prod` se fuerzan `spring.graphql.schema.introspection.enabled=false` y `spring.graphql.graphiql.enabled=false`, salvo `introspection-in-production=true`. En otros perfiles no se toca nada.
- **CorrelationIdWebInterceptor**: lee `X-Request-ID` (saneado igual que el filtro del core, o lo genera), lo deja en el contexto GraphQL (`correlationId`), en el MDC durante la ejecucion y en el header de respuesta.

## Configuracion (`app.infra.graphql.*`)
| Propiedad | Default | Descripcion |
|---|---|---|
| `enabled` | `true` | Apaga todo el starter |
| `max-depth` | `10` | Profundidad maxima de consulta |
| `max-complexity` | `200` | Complejidad maxima de consulta |
| `introspection-in-production` | `false` | `true` mantiene introspeccion y GraphiQL con perfil production/prod |

## Uso
```xml
<dependency><groupId>com.nacionservicios.emv</groupId><artifactId>graphql-spring-boot-starter</artifactId></dependency>
<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-graphql</artifactId></dependency>
```
El contrato (`src/main/resources/graphql/*.graphqls`) se escribe a mano. Los controladores llaman a los mismos puertos de entrada que REST.

## Evitar N+1 (DataLoader)
No hay helper propio: Spring ya lo resuelve con `@BatchMapping`.
```java
@BatchMapping
Map<Order, Customer> customer(List<Order> orders) {   // una sola consulta para todos los pedidos
    return customers.findByIds(orders.stream().map(Order::customerId).toList());
}
```
Preferir `@BatchMapping` a `@SchemaMapping` en campos que cargan una relacion; para casos finos, `BatchLoaderRegistry`.

## Notas
- La correlacion en MDC cubre los data fetchers que corren en el hilo de la peticion; en otros hilos usar `env.getGraphQlContext().get("correlationId")`.
- Autenticacion: la cadena HTTP (JWT) protege `/graphql`; los errores de seguridad los maneja Spring Security.
