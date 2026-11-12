# ai-spring-boot-starter

`AiGateway` sobre Spring AI (`ChatClient`) con las reglas del ecosistema ya incluidas. Decision: `docs/adr/ADR-004`.

## Uso

1. Agregar este starter y **el starter de Spring AI del proveedor** (Anthropic por defecto en el archetype):

```xml
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-starter-model-anthropic</artifactId>
</dependency>
```

2. La key SIEMPRE por entorno o Secret Manager, nunca literal:

```yaml
spring:
  ai:
    anthropic:
      api-key: ${ANTHROPIC_API_KEY}
```

3. Inyectar el puerto (la capa `application` no depende de Spring AI):

```java
AiResponse r = gateway.ask("Sos un asistente de conciliacion", "Resumi este error: ...");
```

Cambiar de proveedor = cambiar el starter de Spring AI y sus `spring.ai.*`; el codigo del servicio no cambia.

## Que hace

| Pieza | Comportamiento |
|---|---|
| `RedactionService` | enmascara PAN (Luhn), email, CBU/CVU y CUIT/CUIL **antes** de enviar el prompt; activo por defecto |
| Retry | solo 429 y 5xx (3 intentos); un 4xx nunca se reintenta |
| Circuit breaker | solo cuenta errores reintentables |
| Metricas | Timer `ai.chat.duration` (tags `provider`, `outcome`), Counter `ai.tokens` (`type=input|output`) |
| `ApiKeyLiteralGuard` | el arranque falla si `spring.ai.*.api-key` es literal en un archivo de configuracion |

El prompt completo nunca se loguea. Los timeouts HTTP se configuran con `spring.http.clients.read-timeout`.

## Properties (`app.infra.ai`)

| Property | Default | Detalle |
|---|---|---|
| `enabled` | `true` | |
| `provider` | `anthropic` | tag de metricas |
| `max-tokens` | `1024` | tope de salida |
| `temperature` | `0.2` | |
| `system-prompt` | | default si la llamada no trae uno |
| `allow-literal-api-key` | `false` | solo pruebas locales descartables |
| `redaction.enabled` | `true` | |
| `retry.max-attempts` / `retry.backoff` | `3` / `500ms` | |

## Tests

`FakeChatModel` (en `src/test`) reemplaza al proveedor: ningun test llama a un modelo real ni consume credito.
