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
