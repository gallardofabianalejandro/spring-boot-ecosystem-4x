# persistence-spring-boot-starter

Auditoria JPA (`createdBy`/`createdDate`/`lastModifiedBy`/`lastModifiedDate`) y una
implementación de `IdempotencyStore` (del core) sobre JDBC. Inerte sin
`spring-boot-starter-data-jpa` en el classpath.

## Qué expone

| Bean | Condición | Reemplazable |
|---|---|---|
| `AuditorAware<String>` (`ConfigurableAuditorAware`) | `EntityManagerFactory` en classpath | sí, `@ConditionalOnMissingBean` |
| `@EnableJpaAuditing` (config anidada) | `app.infra.persistence.auditing-enabled=true` (default) | apagable sin perder el resto |
| `IdempotencyStore` (`JdbcIdempotencyStore`) | `JdbcTemplate` en classpath + opt-in explícito | sí — solo se activa si el consumidor lo pide |

Clases reutilizables sin bean: `BaseAuditableEntity` (`@MappedSuperclass`, requiere que la
entidad concreta declare `@Entity` y listeners hereden de `AuditingEntityListener`).

## Properties (`app.infra.persistence.*`)

| Property | Tipo | Default | Descripción |
|---|---|---|---|
| `app.infra.persistence.enabled` | boolean | `true` | Apaga todo el starter |
| `app.infra.persistence.auditing-enabled` | boolean | `true` | `@EnableJpaAuditing` + `AuditorAware` default |
| `app.infra.persistence.idempotency.enabled` | boolean | `false` | Activa `JdbcIdempotencyStore` — opt-in explícito |
| `app.infra.persistence.idempotency.table-name` | String | `idempotency_keys` | Tabla del store, con schema opcional (`ordering.idempotency_keys`) — para apps con un schema por módulo |

## Migración requerida para `JdbcIdempotencyStore`

```sql
CREATE TABLE idempotency_keys (
  key         VARCHAR(255) PRIMARY KEY,
  status      VARCHAR(20)  NOT NULL,
  expires_at  TIMESTAMP    NOT NULL
);
```

No se aplica automáticamente — el consumidor la agrega a su propia migración Flyway.

## Por qué reemplaza código existente

`ConfigurableAuditorAware` consolida el `AuditAwareImpl` triplicado en
`easybytesAccounts` (`accounts`, `cards`, `loans`) — los tres eran idénticos salvo el
string hardcodeado del actor (`"ACCOUNTS_MS"`, etc.). Acá el actor se resuelve una
sola vez desde `spring.application.name`, sin tocar código por microservicio.

## Uso en un consumidor

```xml
<dependency>
    <groupId>com.nacionservicios.emv</groupId>
    <artifactId>persistence-spring-boot-starter</artifactId>
</dependency>
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-data-jpa</artifactId>
</dependency>
```

```java
@Entity
@Table(name = "customers")
public class Customer extends BaseAuditableEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    // ...
}
```

## Inbox transaccional (consumidor idempotente sin perdida)

El `IdempotencyStore` toma la clave, ejecuta y marca completada en pasos separados: si el proceso muere despues de tomarla y antes de aplicar el efecto, la reentrega ve la clave en curso, se descarta y se confirma, y el efecto se pierde. El `InboxExecutor` guarda la marca y aplica el efecto en **una sola transaccion**:

```yaml
app:
  infra:
    persistence:
      inbox:
        enabled: true          # tabla db/inbox/inbox.sql (PK consumer, source, event_id)
        table-name: inbox
```

```java
@KafkaListener(topics = "orders.v1", groupId = "cart-clear")
void listen(ConsumerRecord<String, OrderPlaced> record, Acknowledgment ack) {
    var key = new InboxExecutor.EventKey("cart.clear", "orders", eventId(record));
    inbox.process(key, () -> clearCart.execute(record.value()));   // marca + efecto, misma transaccion
    ack.acknowledge();                                             // solo si process() retorno sin excepcion
}
```

- Mismo evento dos veces: el efecto corre una sola vez (`process` devuelve `false` en la segunda).
- El efecto lanza: se revierte todo, no queda marca y la reentrega lo aplica.
- Caida despues del commit y antes del ACK: el broker reentrega, la marca existe y no hay segundo efecto.
- Dos consumidores logicos del mismo evento (`consumer` distinto) progresan cada uno.
- Efectos sobre terceros (correo, cobro externo) no son transaccionales: guardar la intencion en la misma transaccion y ejecutarla en un worker con clave propia.
- `purgeOlderThan(Duration)` borra marcas viejas; la retencion debe superar el maximo de reentrega del broker. Requiere PostgreSQL.
