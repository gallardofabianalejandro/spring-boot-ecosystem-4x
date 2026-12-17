# Mongo Spring Boot Starter

Spring Data MongoDB starter con auditoría automática integrada. Proporciona una clase base abstracta `BaseDocument` con campos de auditoría heredables y configuración automática de `AuditorAware`.

## Propiedades

| Propiedad | Tipo | Default | Descripción |
|-----------|------|---------|-------------|
| `app.infra.mongo.enabled` | Boolean | `true` | Habilita el starter de MongoDB |
| `app.infra.mongo.auditing-enabled` | Boolean | `true` | Habilita auditoría automática (createdBy, createdAt, lastModifiedBy, lastModifiedAt) |

## Uso

### Definir una entidad MongoDB con auditoría

```java
import com.nacionservicios.emv.mongo.domain.BaseDocument;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "users")
public class User extends BaseDocument {
    private String name;
    private String email;
    
    // getters y setters
}
```

### Configurar la aplicación

```yaml
spring:
  application:
    name: my-service
  data:
    mongodb:
      uri: mongodb://localhost:27017/mydb

app:
  infra:
    mongo:
      enabled: true
      auditing-enabled: true
```

### Utilizar en un repositorio

```java
import org.springframework.data.mongodb.repository.MongoRepository;

public interface UserRepository extends MongoRepository<User, String> {
}
```

Los campos de auditoría se poblaran automáticamente:
- `createdBy`: nombre de la aplicación (desde `spring.application.name`)
- `createdAt`: timestamp de creación
- `lastModifiedBy`: nombre de la aplicación
- `lastModifiedAt`: timestamp de última modificación

## Dependencias

- Spring Boot 4.1.1+
- Spring Data MongoDB
- core-spring-boot-starter

## Nota

Este starter es inerte si `spring-boot-starter-data-mongodb` no está en el classpath.

## Read models: `MongoReadModelRepository`

Implementa el puerto `ReadModelRepository<T>` del core para vistas denormalizadas alimentadas por eventos (CQRS del lado de lectura). La escritura es solo `upsertIfNewer(id, version, documento)`: la version vive en `_pv` y se compara en el servidor, asi que un evento repetido o fuera de orden no pisa un estado mas nuevo (probado con 40 versiones en carrera: gana la mayor).

```java
@Bean
ReadModelRepository<OrderView> orderViews(MongoTemplate template) {
    return new MongoReadModelRepository<>(template, OrderView.class);
}

// consumidor del evento, con Inbox para no perder ni duplicar:
inbox.process(new EventKey("order-view", "orders", eventId),
        () -> views.upsertIfNewer(orderId, event.version(), toView(event)));
```

- `findByIds` trae varios en una consulta (el BFF compone un detalle sin N+1); `findPage` devuelve `PageResponse`.
- La vista es **reconstruible**: se repite la proyeccion desde los eventos, o desde la tabla de origen, con versiones crecientes.
- Es consistencia eventual: la API debe poder mostrar `version` o la hora de la ultima actualizacion.
