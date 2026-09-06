# gRPC Spring Boot Starter

Soporte para servidores gRPC en Boot 4 / Java 25 con propagación de correlation-id.

## Features

- **MdcPropagatingServerInterceptor** que propaga correlation-id desde metadata gRPC al MDC
- Lee el header `x-request-id` de metadata gRPC y lo pone bajo la clave `CORRELATION_ID` en el MDC
- Restauración automática del contexto de MDC al completar o cancelar la llamada RPC
- Patrón idéntico al de `MdcCorrelationIdFilter` del core starter

## Configuration

| Property | Type | Default | Description |
|----------|------|---------|-------------|
| `app.infra.grpc.enabled` | boolean | `true` | Activa el MdcPropagatingServerInterceptor |
| `app.infra.grpc.mdc-propagation-enabled` | boolean | `true` | Habilita propagación de correlation-id en metadata gRPC |

### Example

```yaml
app:
  infra:
    grpc:
      enabled: true
      mdc-propagation-enabled: true
```

## Usage

El starter proporciona un bean `MdcPropagatingServerInterceptor` que debe registrarse en tu servidor gRPC.

Si usas Spring gRPC (future releases), el interceptor se registrará automáticamente.
Para ahora, agrégalo manualmente a tu configuración de gRPC:

```java
@Configuration
public class GrpcServerConfig {
    
    @Bean
    public ServerInterceptor mdcPropagatingInterceptor(MdcPropagatingServerInterceptor interceptor) {
        return interceptor;
    }
}
```

El correlation-id se propaga automáticamente desde los requests gRPC entrantes.

## Dependencies

- `core-spring-boot-starter` (obligatorio)
- `io.grpc:grpc-core` (opcional, necesario para usar gRPC)

## Related

- [core-spring-boot-starter](../core-spring-boot-starter) — MDC y correlation-id
- [httpclient-spring-boot-starter](../httpclient-spring-boot-starter) — Propagación en requests HTTP salientes
