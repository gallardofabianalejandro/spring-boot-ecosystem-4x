# observability-spring-boot-starter

Probes de actuator, tageo de metricas Micrometer por `spring.application.name`
y un fragment de logback JSON con `LogstashEncoder`. Ninguna dependencia
pesada es obligatoria.

## Que expone

| Bean | Condicion | Reemplazable |
|---|---|---|
| `MeterRegistryCustomizer<MeterRegistry>` (tag `application`) | `MeterRegistryCustomizer` en classpath (via actuator u opentelemetry) | si, `@ConditionalOnMissingBean` |
| Probes liveness/readiness | las aporta `spring-boot-starter-actuator` directamente, sin bean propio | via properties de actuator |

Recurso sin bean: `logback-platform-defaults.xml` (fragment `<included>`) con
appender JSON via `LogstashEncoder`.

## Properties (`app.infra.observability.*`)

| Property | Tipo | Default | Descripcion |
|---|---|---|---|
| `app.infra.observability.enabled` | boolean | `true` | Apaga todo el starter |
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

### Logback JSON

En el `logback-spring.xml` del consumidor:

```xml
<include resource="logback-platform-defaults.xml"/>
```

Requiere `net.logstash.logback:logstash-logback-encoder` en el classpath del
consumidor (dependencia optional de este starter).

## Por que no hay un @Bean explicito de probes

`spring-boot-starter-actuator` ya registra `livenessStateHealthIndicator` y
`readinessStateHealthIndicator` con `management.endpoint.health.probes.enabled=true`
sin intervencion de este starter -- agregar un bean propio solo duplicaria lo
que Boot ya resuelve.
