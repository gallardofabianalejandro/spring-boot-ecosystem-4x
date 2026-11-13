# redis-spring-boot-starter

`IdempotencyStore` (del core) e implementación de `DistributedLock` sobre Redis
(operaciones `SET NX` atómicas vía `StringRedisTemplate`). Se evalúa **antes**
que `CoreAutoConfiguration` (`@AutoConfiguration(before = CoreAutoConfiguration.class)`)
para que, cuando Redis esté presente, su `IdempotencyStore` gane sobre el
in-memory default.

## Qué expone

| Bean | Condición | Reemplazable |
|---|---|---|
| `IdempotencyStore` (`RedisIdempotencyStore`) | `RedisConnectionFactory` en classpath | sí, `@ConditionalOnMissingBean` |
| `DistributedLock` (`RedisDistributedLock`) | `RedisConnectionFactory` + opt-in | sí, `@ConditionalOnMissingBean` |

## Properties (`app.infra.redis.*`)

| Property | Tipo | Default | Descripción |
|---|---|---|---|
| `app.infra.redis.enabled` | boolean | `true` | Activa ambos beans (IdempotencyStore + DistributedLock) |
| `app.infra.redis.cache.default-ttl` | Duration | `PT10M` | **Sin efecto.** La cache la gestiona Spring Boot: usar `spring.cache.type=redis` y `spring.cache.redis.time-to-live` (el molde ya lo configura) |
| `app.infra.redis.distributed-lock.enabled` | boolean | `true` | Activa `DistributedLock` por separado |

## Ordenamiento de auto-configuraciones

Este starter registra la suya **antes** que `CoreAutoConfiguration`, para que en
presencia de Redis, el `IdempotencyStore` de Redis prevalezca sobre el in-memory.

```java
@AutoConfiguration(
    before = CoreAutoConfiguration.class,
    afterName = "org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration"
)
```

Esto asegura:
1. Se carga la auto-configuración de Redis de Spring Boot
2. Se carga la nuestra (antes de Core)
3. El Core se carga al final

Si el consumidor No trae Redis, los beans de esta auto-config no se registran
(gracias a `@ConditionalOnClass(RedisConnectionFactory.class)`).

## Uso en un consumidor

```xml
<dependency>
    <groupId>com.nacionservicios.emv</groupId>
    <artifactId>redis-spring-boot-starter</artifactId>
</dependency>
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-data-redis</artifactId>
</dependency>
```

```yaml
spring:
  redis:
    host: localhost
    port: 6379

app:
  infra:
    redis:
      enabled: true
      distributed-lock:
        enabled: true
      cache:
        default-ttl: PT5M
```

La `IdempotencyStore` quedará disponible automáticamente en el context.
Si se declara una bean custom, esta auto-config se retira.

## Diferencia respecto del 3.x

Este es el puerto inicial para Boot 4 / Java 25 desde `redis-spring-boot-starter` 1.x.
No hay compatibilidad con 3.x.
