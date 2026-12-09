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
