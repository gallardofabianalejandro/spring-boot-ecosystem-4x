# gRPC Spring Boot Starter

Propagación de correlation-id al MDC en el servidor gRPC, sobre la
auto-configuración nativa de gRPC de Spring Boot 4.1.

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

## Configuration

| Property | Type | Default | Description |
|----------|------|---------|-------------|
| `app.infra.grpc.enabled` | boolean | `true` | Apaga todo el starter |
| `app.infra.grpc.mdc-propagation-enabled` | boolean | `true` | Registra (o no) el `MdcPropagatingServerInterceptor` |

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

## Orden de interceptores

`ServerInterceptors.interceptForward` los invoca en el orden de la lista, ordenada
ascendente por `@Order`:

| Order | Interceptor | Origen |
|---|---|---|
| `-100` | `MdcPropagatingServerInterceptor` | este starter |
| `0` | `ObservationGrpcServerInterceptor` | `spring-boot-grpc-server` |
| sin `@Order` | `GrpcExceptionHandlerInterceptor` (`@GrpcAdvice`) | `spring-boot-grpc-server` |

Sobreescribir el bean (`@ConditionalOnMissingBean`) con un `@Order` propio cambia
esa posición.

## Dependencies

- `core-spring-boot-starter` (obligatorio)
- `io.grpc:grpc-core` (optional)
- `org.springframework.grpc:spring-grpc-core` (optional, solo para la anotación)

## Related

- [core-spring-boot-starter](../core-spring-boot-starter) — MDC y correlation-id
- [httpclient-spring-boot-starter](../httpclient-spring-boot-starter) — propagación en requests HTTP salientes
- `docs/adr/ADR-002-grpc-global-interceptor.md` — por qué se pasó de cableado manual a `@GlobalServerInterceptor`
