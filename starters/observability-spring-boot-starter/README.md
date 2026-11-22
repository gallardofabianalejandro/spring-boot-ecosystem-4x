# observability-spring-boot-starter

Probes de actuator, tageo de metricas Micrometer por `spring.application.name` y
el campo `application` en el JSON del logging estructurado **nativo** de Boot 4.
Ninguna dependencia pesada es obligatoria.

## Que expone

| Bean / componente | Condicion | Reemplazable |
|---|---|---|
| `MeterRegistryCustomizer<MeterRegistry>` (tag `application`) | `MeterRegistryCustomizer` en classpath (via actuator u opentelemetry) | si, `@ConditionalOnMissingBean` |
| `StructuredLoggingEnvironmentPostProcessor` | solo si el consumidor activo `logging.structured.format.*` | si, definiendo `logging.structured.json.add.application` |
| Probes liveness/readiness | las aporta `spring-boot-starter-actuator` directamente, sin bean propio | via properties de actuator |

## Properties (`app.infra.observability.*`)

| Property | Tipo | Default | Descripcion |
|---|---|---|---|
| `app.infra.observability.enabled` | boolean | `true` | Apaga todo el starter (incluido el post-processor de logging) |
| `app.infra.observability.actuator-probes-enabled` | boolean | `true` | Documenta que las probes de actuator estan activas |
| `app.infra.observability.timed-use-cases-enabled` | boolean | `true` | Reservado para instrumentacion de use cases (starter futuro) |

## Uso en un consumidor

```xml
<dependency>
    <groupId>com.nacionservicios.emv</groupId>
    <artifactId>observability-spring-boot-starter</artifactId>
</dependency>
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-actuator</artifactId>
</dependency>
```

`application.yml` recomendado:

```yaml
management:
  endpoint:
    health:
      probes:
        enabled: true
  endpoints:
    web:
      exposure:
        include: health,info,prometheus
```

## Logs JSON

Boot 4 emite JSON de forma nativa. **Una property, sin dependencias extra y sin
`logback-spring.xml`:**

```yaml
logging:
  structured:
    format:
      console: logstash   # o ecs, o gelf
```

El formato `logstash` emite `@timestamp`, `@version`, `message`, `logger_name`,
`thread_name`, `level`, `level_value`, el MDC completo plano (sin prefijo, salvo que
se defina `logging.structured.json.context.prefix`), `tags` y `stack_trace`. Es
decir: `correlationId`, `tenantId`, `messageId`, `idempotencyKey` del core starter
salen como campos de primer nivel del JSON.

Este starter agrega ademas el campo de plataforma `application`, tomado de
`spring.application.name`, sin que el servicio tenga que acordarse:

```json
{"@timestamp":"...","level":"INFO","correlationId":"abc-123","application":"pagos-svc","message":"..."}
```

Reglas del post-processor:

- Sin `logging.structured.format.console` ni `.file` → **no hace nada**. Tener el
  starter no convierte a JSON los logs de consola de un entorno local.
- Definir `logging.structured.json.add.application` en el servicio gana siempre
  (el default se agrega con `addLast`).
- `app.infra.observability.enabled=false` lo desactiva.

Recomendacion de perfiles: activar `logging.structured.format.console=logstash` en
`application-production.yml` / `application-dev.yml` y dejar el formato legible en
`local`.

### Migracion desde `logback-platform-defaults.xml` (version 2.0.0)

La version 2.0.0 traia un fragment `logback-platform-defaults.xml` con
`LogstashEncoder` que el consumidor incluia a mano en su `logback-spring.xml`.
Se elimino en 2.1.0 (ver `docs/adr/ADR-003-native-structured-logging.md`):

1. Borrar el `<include resource="logback-platform-defaults.xml"/>` del
   `logback-spring.xml` (y el archivo entero, si solo tenia eso).
2. Agregar `logging.structured.format.console: logstash` en el `application.yml`
   del perfil que corresponda.
3. Quitar `net.logstash.logback:logstash-logback-encoder` del pom si estaba
   declarado explicitamente.

## Por que no hay un @Bean explicito de probes

`spring-boot-starter-actuator` ya registra `livenessStateHealthIndicator` y
`readinessStateHealthIndicator` con `management.endpoint.health.probes.enabled=true`
sin intervencion de este starter -- agregar un bean propio solo duplicaria lo
que Boot ya resuelve.

## Exportar logs por OTLP

Boot no trae el appender de logback de OpenTelemetry. El servicio lo declara y este starter lo conecta:

1. Dependencia (version desde `platform-bom`): `io.opentelemetry.instrumentation:opentelemetry-logback-appender-1.0`.
2. En `logback-spring.xml`, un appender `io.opentelemetry.instrumentation.logback.appender.v1_0.OpenTelemetryAppender` agregado al logger raiz.
3. `management.opentelemetry.logging.export.otlp.endpoint` y `management.logging.export.otlp.enabled=true`.

`OpenTelemetryLogAppenderAutoConfiguration` registra un bean `@Lazy(false)` que llama a `OpenTelemetryAppender.install(openTelemetry)` al arrancar. Es no perezoso a proposito: con `spring.main.lazy-initialization=true` nadie pide ese bean y los logs no salian. Se apaga con `app.infra.observability.enabled=false`.
