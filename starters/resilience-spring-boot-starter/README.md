# Resilience Spring Boot Starter

Integración de Resilience4j para patrones de resiliencia en Boot 4 / Java 25.

## Features

- **Conditional activation** de Resilience4j si está en el classpath
- Soporte para **circuit breakers**, **retries**, **rate limiters**, y **bulkheads**
- Autoconfiguration que se activa solo si Resilience4j está presente
- Compatible con Spring Framework 7's native `@Retry` declarativo (opcional)

## Configuration

| Property | Type | Default | Description |
|----------|------|---------|-------------|
| `app.infra.resilience.enabled` | boolean | `true` | Activa la autoconfiguration de Resilience4j |
| `app.infra.resilience.resilience4j-enabled` | boolean | `false` | Flag explícito para habilitar Resilience4j si está en el classpath |

### Example

```yaml
app:
  infra:
    resilience:
      enabled: true
      resilience4j-enabled: true

resilience4j:
  circuitbreaker:
    instances:
      myServiceCb:
        registerHealthIndicator: true
        slidingWindowSize: 100
        failureRateThreshold: 50
```

## Usage

Una vez que Resilience4j esté habilitado, puedes usar decoradores en tus métodos:

```java
@Service
@RequiredArgsConstructor
public class MyService {
    private final CircuitBreakerRegistry circuitBreakerRegistry;
    
    @CircuitBreaker(name = "myServiceCb")
    public String callExternalService() {
        return restClient.get().uri("...").retrieve().body(String.class);
    }
}
```

### Spring Framework 7 Native Retry

Spring Framework 7 incluye soporte para `@Retry` declarativo sin necesidad de `spring-retry`:

```java
@Service
public class MyService {
    @Retry(maxAttempts = 3, backoff = @Backoff(delay = 100))
    public String callWithRetry() {
        // Tu lógica aquí
    }
}
```

## Dependencies

- `core-spring-boot-starter` (obligatorio)
- `io.github.resilience4j:resilience4j-spring-boot4:2.4.0` (optional)
- `org.springframework:spring-retry` (optional, para @Retry legacy)

## Related

- [core-spring-boot-starter](../core-spring-boot-starter) — Base del ecosistema
- [httpclient-spring-boot-starter](../httpclient-spring-boot-starter) — Cliente HTTP con recuperación automática
