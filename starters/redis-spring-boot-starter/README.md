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

## Cache segura: la clave incluye de quien es el dato

Una clave sin dueno ("user_profile") convierte la cache en una fuga entre usuarios. Reglas:

1. **La clave incluye todo lo que hace unico el dato** (usuario, tenant, idioma, permisos). Para datos por usuario usar `@Cacheable(cacheNames = "profile", keyGenerator = "scopedKeyGenerator")` y registrar un `CacheScopeProvider` (por ejemplo `() -> tenant + ":" + userId`). El generador **falla** si hay proveedor y devuelve vacio, o si no hay proveedor ni parametros: mejor un error en el primer test que datos de otro usuario.
2. **Invalidar al cambiar el dato:** `@CacheEvict` o `@CachePut` en el caso de uso que lo escribe, con la misma clave.
3. **TTL maximo por si la invalidacion falla:** `spring.cache.redis.time-to-live` global y `app.infra.redis.cache.ttl.<nombre>=PT1M` por cache (los datos de usuario con TTL corto).
4. **Respuestas HTTP con datos de usuario:** `Cache-Control: private`, nunca cache compartida sin el usuario en la clave.
5. Un test de aislamiento por cache de usuario: dos usuarios piden lo mismo y no comparten el resultado.

## Cache hibrida (L1 local + L2 Redis)

Opt-in. Pone un L1 Caffeine por instancia delante de la cache de Redis que ya arma Spring Boot (`spring.cache.type=redis`): una lectura repetida se sirve de memoria, sin ir a Redis. `evict` y `clear` borran L2 y L1 propio, y publican un mensaje en un canal de Redis para que las otras instancias borren su L1. `put` escribe L2 y L1 propio, y no invalida a las otras.

```xml
<dependency>
    <groupId>com.github.ben-manes.caffeine</groupId>
    <artifactId>caffeine</artifactId>
</dependency>
```

```yaml
app:
  infra:
    redis:
      cache:
        hybrid:
          enabled: true
          local-ttl: PT30S
```

| Property | Tipo | Default | Descripcion |
|---|---|---|---|
| `app.infra.redis.cache.immediate-writes` | boolean | `true` | Escrituras de cache inmediatas (Spring Data Redis 4.x escribe en segundo plano por defecto y un `evict` podria no verse en la lectura siguiente) |
| `app.infra.redis.cache.hybrid.enabled` | boolean | `false` | Activa la cache hibrida; requiere Caffeine en el classpath |
| `app.infra.redis.cache.hybrid.local-ttl` | Duration | `PT30S` | Vida de una entrada en L1 |
| `app.infra.redis.cache.hybrid.local-max-size` | long | `1000` | Maximo de entradas de L1 por cache |
| `app.infra.redis.cache.hybrid.channel` | String | `app:cache:invalidate` | Canal pub/sub de invalidacion |

**Cuando usarla:** datos que se leen mucho y cambian poco, donde ahorrar el viaje a Redis importa (catalogos, configuracion, perfiles de solo lectura).

**Limites:**
- Consistencia eventual acotada por `local-ttl`: una instancia puede servir un valor viejo hasta que llegue la invalidacion o venza su L1. Si el mensaje se pierde (pub/sub no entrega ni reintenta), el tope es `local-ttl`.
- Un `@CachePut` o `put` solo actualiza el L1 de la instancia que escribe; para que las demas lo vean antes, usar `@CacheEvict`.
- No usarla para datos que no toleren leer un valor desactualizado (saldos, stock, permisos).
- Si Redis falla en una lectura, la excepcion sube al consumidor (`CacheErrorHandler`); el L1 no la enmascara.
- Con la cache hibrida el starter fuerza escrituras inmediatas en el `RedisCacheWriter` (por defecto Spring Data Redis escribe en segundo plano y un `evict` podria no estar aplicado cuando llega la invalidacion).
- El bean `CacheManager` pasa a ser un `HybridCacheManager`, no un `RedisCacheManager`.
- Las claves y `ScopedKeyGenerator` no cambian; L1 usa la clave en su forma de texto.

## KeyValueStore con version (cesta, estado de corta vida)

`KeyValueStore<V>` guarda un valor JSON con TTL y version. `putIfVersion` y `deleteIfVersion` comparan y escriben en un script Lua (una sola operacion atomica):

```java
var store = new RedisKeyValueStore<>(redisTemplate, jsonMapper, Cart.class, "cart");
var cart = store.get(userId);                                        // Optional<Versioned<Cart>>
store.putIfVersion(userId, cart.version(), updated, Duration.ofDays(7)); // vacio si otro lo cambio
// al confirmar el pedido, el consumidor del evento limpia solo si la cesta no cambio despues:
store.deleteIfVersion(userId, versionDelPedido);
```

Para no perder la cesta, Redis debe persistir: el compose del archetype levanta `redis-server --appendonly yes --appendfsync everysec` con volumen (se puede perder como maximo ~1 s de escrituras ante una caida) y en produccion conviene una replica. Para que el borrado sobreviva a una reentrega del evento, combinarlo con el Inbox del starter `persistence` (marca durable en la base del servicio).
