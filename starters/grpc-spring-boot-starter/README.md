# gRPC Spring Boot Starter

Piezas transversales para gRPC sobre la auto-configuración nativa de Spring Boot
(servidor y cliente): correlation-id, autenticación JWT, contrato de errores,
idempotency-key y cliente con deadline/retry. Cada pieza se apaga por propiedad.

## Features

- **MdcPropagatingServerInterceptor**: lee la metadata `x-request-id` de la llamada
  gRPC y la pone en el MDC bajo `correlationId` (clave del core starter).
- Sanitiza el valor entrante con `AppConstants.CORRELATION_ID_SANITIZE_REGEX` y
  genera un id si la metadata no lo trae — mismo contrato que
  `MdcCorrelationIdFilter` del core starter para HTTP.
- Restaura el MDC previo al completar o cancelar la llamada (nunca `MDC.clear()`).
- Se registra como `@GlobalServerInterceptor` con `@Order(-100)`: **la
  auto-configuración nativa de Boot 4.1 lo aplica sola a todos los servicios**, por
  delante del `ObservationGrpcServerInterceptor` de Boot (`@Order(0)`).

- **JwtServerInterceptor**: valida el Bearer de `authorization` con el mismo `JwtDecoder` que usa REST.
  Sin token o inválido: `UNAUTHENTICATED`; sin scope: `PERMISSION_DENIED`. Deja el sujeto y claims en
  `GrpcCallerContext` y el `Authentication` en `GrpcAuthentication`.
- **ErrorMappingServerInterceptor**: excepción de dominio a `Status` + `ErrorInfo` (reason = código de
  negocio, domain = servicio). Lo no mapeado sale como `INTERNAL` sin detalle.
- **IdempotencyKeyServerInterceptor**: la metadata `idempotency-key` queda en `GrpcCallerContext`.
- **GrpcClientInterceptor / GrpcChannelRegistry**: `x-request-id` desde el MDC, `authorization` y deadline
  por defecto; canales nombrados con retry de `UNAVAILABLE`.

## Configuration

| Property | Type | Default | Description |
|----------|------|---------|-------------|
| `app.infra.grpc.enabled` | boolean | `true` | Apaga todo el starter |
| `app.infra.grpc.mdc-propagation-enabled` | boolean | `true` | Registra (o no) el `MdcPropagatingServerInterceptor` |
| `app.infra.grpc.idempotency-enabled` | boolean | `true` | Registra el interceptor de `idempotency-key` |
| `app.infra.grpc.auth.enabled` | boolean | `true` | Interceptor JWT; solo se registra si hay un bean `JwtDecoder` |
| `app.infra.grpc.auth.public-methods` | list | health y reflection | `servicio/Metodo`, `servicio/*` o `*` sin autenticación |
| `app.infra.grpc.auth.required-scopes` | map | vacío | Scopes exigidos por servicio o método completo |
| `app.infra.grpc.errors.enabled` | boolean | `true` | Mapeo de errores a `Status` + `ErrorInfo` |
| `app.infra.grpc.errors.domain` | string | nombre del servicio gRPC | Valor de `ErrorInfo.domain` |
| `app.infra.grpc.client.enabled` | boolean | `true` | Interceptor de cliente y registro de canales |
| `app.infra.grpc.client.default-deadline` | duration | `2s` | Deadline si la llamada no trae uno; `0` lo desactiva |
| `app.infra.grpc.client.channels.<n>.address` | string | — | Target gRPC (`host:puerto`, `dns:///host:puerto`) |
| `app.infra.grpc.client.channels.<n>.plaintext` | boolean | `false` | Sin TLS (solo redes internas/local) |
| `app.infra.grpc.client.channels.<n>.deadline` | duration | `default-deadline` | Deadline propio del canal |
| `app.infra.grpc.client.channels.<n>.retry.enabled` | boolean | `false` | Reintenta solo `UNAVAILABLE` |
| `app.infra.grpc.client.channels.<n>.retry.max-attempts` | int | `3` | Intentos totales |
| `app.infra.grpc.client.channels.<n>.retry.initial-backoff` / `max-backoff` | duration | `100ms` / `2s` | Backoff exponencial |
| `app.infra.grpc.client.channels.<n>.retry.backoff-multiplier` | double | `2.0` | Multiplicador |

```yaml
app:
  infra:
    grpc:
      enabled: true
      mdc-propagation-enabled: true
```

## Uso

### Con el servidor gRPC nativo de Boot 4.1 (recomendado)

```xml
<dependency>
    <groupId>com.nacionservicios.emv</groupId>
    <artifactId>grpc-spring-boot-starter</artifactId>
</dependency>
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-grpc-server</artifactId>
</dependency>
```

No hace falta nada más: `DefaultGrpcServiceConfigurer` descubre los beans
`ServerInterceptor` anotados con `@GlobalServerInterceptor` y los aplica a todos
los servicios. El correlation-id ya está en el MDC cuando corre la lógica del
servicio.

Para desactivar la auto-configuración nativa del servidor gRPC (sin tocar este
starter): `spring.grpc.server.enabled=false`.

### Sin Spring gRPC (servidor gRPC construido a mano)

`org.springframework.grpc:spring-grpc-core` es `optional`: si no está en el
classpath, el bean se registra igual y la anotación queda inerte. El consumidor lo
cablea a mano:

```java
Server server = ServerBuilder.forPort(9090)
        .addService(ServerInterceptors.interceptForward(miServicio, mdcInterceptor))
        .build();
```

## Autenticación y scopes

Con un bean `JwtDecoder` (por ejemplo el del `security-spring-boot-starter` en modo resource) el
interceptor se registra solo; sin decoder no existe. Las claves de `required-scopes` llevan corchetes
porque contienen puntos o barras:

```yaml
app:
  infra:
    grpc:
      auth:
        public-methods: ["grpc.health.v1.Health/*", "grpc.reflection.v1.ServerReflection/*"]
        required-scopes:
          "[orders.v1.OrderService]": orders:read
          "[orders.v1.OrderService/Cancel]": orders:write
```

Un método usa la entrada de su nombre completo si existe y si no la de su servicio. En el handler:
`GrpcCallerContext.subject()`, `GrpcCallerContext.caller()` (claims, scopes), `GrpcAuthentication.current()`,
`GrpcCallerContext.idempotencyKey()`. Se leen en el hilo del handler.

## Errores

`DomainErrorMapping` traduce una excepción a `MappedError(code, reason, message)`. Por defecto
`ErrorHandlingDomainErrorMapping` delega en `DomainErrorCatalog` de error-handling, la misma tabla
excepción -> código -> status que usan REST y GraphQL (404 `NOT_FOUND`, 409 `ALREADY_EXISTS`, 503 `UNAVAILABLE`, etc.).
Para otros tipos, un bean `DomainErrorMapping` propio.
Los `StatusRuntimeException` lanzados a mano se respetan tal cual.

## Cliente

```java
ManagedChannel canal = registry.channel("pagos");           // canal nombrado de la configuración
var stub = PagosGrpc.newBlockingStub(canal);
```

Con el cliente nativo de Spring gRPC el `GrpcClientInterceptor` se aplica solo (es `@GlobalClientInterceptor`)
con el `default-deadline` global. Para el token, un bean `GrpcTokenSupplier`; sin él se reenvía el del
llamante entrante. El retry usa el reintento nativo de gRPC (service config) y solo conviene en canales de
operaciones idempotentes.

## REST vs gRPC por configuración

El puerto de salida del dominio no cambia; hay un adaptador por transporte y una propiedad elige cuál se
registra:

```java
@Component
@ConditionalOnProperty(prefix = "app.clients.pagos", name = "transport", havingValue = "rest", matchIfMissing = true)
class PagosRestAdapter implements PagosPort {
    // @HttpExchange / RestClient
}

@Component
@ConditionalOnProperty(prefix = "app.clients.pagos", name = "transport", havingValue = "grpc")
class PagosGrpcAdapter implements PagosPort {
    private final PagosGrpc.PagosBlockingStub stub;

    PagosGrpcAdapter(GrpcChannelRegistry registry) {
        this.stub = PagosGrpc.newBlockingStub(registry.channel("pagos"));
    }
}
```

```yaml
app.clients.pagos.transport: grpc
app.infra.grpc.client.channels.pagos.address: pagos:9090
```

## Orden de interceptores

`ServerInterceptors.interceptForward` los invoca en el orden de la lista, ordenada
ascendente por `@Order`:

| Order | Interceptor | Origen |
|---|---|---|
| `-100` | `MdcPropagatingServerInterceptor` | este starter |
| `-90` | `ErrorMappingServerInterceptor` | este starter |
| `-80` | `JwtServerInterceptor` | este starter |
| `-70` | `IdempotencyKeyServerInterceptor` | este starter |
| `0` | `ObservationGrpcServerInterceptor` | `spring-boot-grpc-server` |
| sin `@Order` | `GrpcExceptionHandlerInterceptor` (`@GrpcAdvice`) | `spring-boot-grpc-server` |

Sobreescribir el bean (`@ConditionalOnMissingBean`) con un `@Order` propio cambia
esa posición.

## Dependencies

- `core-spring-boot-starter` (obligatorio)
- `io.grpc:grpc-core` (optional)
- `io.grpc:grpc-protobuf` (optional, `ErrorInfo` y `StatusProto`)
- `spring-boot-starter-security-oauth2-resource-server` (optional, interceptor JWT)
- `error-handling-spring-boot-starter` (optional, mapeo de errores por defecto)
- `org.springframework.grpc:spring-grpc-core` (optional, solo para la anotación)

## Related

- [core-spring-boot-starter](../core-spring-boot-starter) — MDC y correlation-id
- [httpclient-spring-boot-starter](../httpclient-spring-boot-starter) — propagación en requests HTTP salientes
- `docs/adr/ADR-002-grpc-global-interceptor.md` — por qué se pasó de cableado manual a `@GlobalServerInterceptor`
