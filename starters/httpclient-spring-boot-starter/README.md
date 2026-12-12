# HTTP Client Spring Boot Starter

Infraestructura compartida para clientes HTTP en Boot 4 / Java 25.

## Features

- **RestClient bean** con configuración centralizada
- **Propagación de correlation-id** desde MDC al header `X-Request-ID` en requests salientes
- **Interceptor de cliente HTTP** (`CorrelationIdPropagatingInterceptor`) que lee del MDC del core starter

## Configuration

| Property | Type | Default | Description |
|----------|------|---------|-------------|
| `app.infra.httpclient.enabled` | boolean | `true` | Activa el RestClient con propagación de correlation-id |

### Example

```yaml
app:
  infra:
    httpclient:
      enabled: true
```

## Usage

El starter proporciona un bean `RestClient` listo para inyectar:

```java
@RestController
@RequiredArgsConstructor
public class MyController {
    private final RestClient restClient;
    
    public void callExternalService() {
        var response = restClient
            .get()
            .uri("https://api.example.com/data")
            .retrieve()
            .body(String.class);
    }
}
```

El correlation-id se propaga automáticamente si está en el MDC (puesto por `MdcCorrelationIdFilter` del core starter).

### Clientes declarativos (`@HttpExchange`) — forma preferida

`RestTemplate` está deprecado desde Spring Framework 7.1 y **no se usa** en el ecosistema (ADR-006; lo hace cumplir el
`ArchitectureTest` de los servicios generados). Cada servicio declara una interfaz y Spring genera el proxy sobre el
`RestClient` del starter:

```java
@HttpExchange("/users")
public interface UserApi {
    @GetExchange("/{id}")
    UserDto byId(@PathVariable long id);
}

@Configuration
class UserApiConfig {
    @Bean
    UserApi userApi(RestClient restClient) {
        return HttpServiceProxyFactory.builderFor(RestClientAdapter.create(restClient))
                .build().createClient(UserApi.class);
    }
}
```

## Dependencies

- `core-spring-boot-starter` (obligatorio)
- `spring-web` (opcional, necesario para RestClient)

## Related

- [core-spring-boot-starter](../core-spring-boot-starter) — MDC y correlation-id
- [error-handling-spring-boot-starter](../error-handling-spring-boot-starter) — Manejo de errores HTTP

## Dependencia necesaria en el servicio

El servicio debe declarar `spring-boot-starter-restclient` (el archetype lo hace con la capacidad `httpclient`). Sin el no existe el `RestClient.Builder` de Boot: el cliente funciona pero no propaga `traceparent` y la traza se corta entre servicios.
