package com.nacionservicios.emv.mongo.domain;

import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;

import java.time.Instant;

/**
 * Clase base abstracta para documentos de MongoDB con auditoría automática.
 *
 * <p>Proporciona campos estándar de auditoría (createdBy, createdAt, lastModifiedBy, lastModifiedAt)
 * que son poblados automáticamente por Spring Data MongoDB si {@link EnableMongoAuditing} está habilitado
 * y un {@link AuditorAware} está registrado.
 *
 * <p>Las subclases concretas deben anotar con {@code @Document} para ser entidades MongoDB:
 * <pre>
 * {@code
 * @Document(collection = "users")
 * public class User extends BaseDocument {
 *     private String name;
 *     // ...
 * }
 * }
 * </pre>
 */
public abstract class BaseDocument {

    @Id
    private String id;

    @CreatedBy
    private String createdBy;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedBy
    private String lastModifiedBy;

    @LastModifiedDate
    private Instant lastModifiedAt;

    protected BaseDocument() {
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(String createdBy) {
        this.createdBy = createdBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public String getLastModifiedBy() {
        return lastModifiedBy;
    }

    public void setLastModifiedBy(String lastModifiedBy) {
        this.lastModifiedBy = lastModifiedBy;
    }

    public Instant getLastModifiedAt() {
        return lastModifiedAt;
    }

    public void setLastModifiedAt(Instant lastModifiedAt) {
        this.lastModifiedAt = lastModifiedAt;
    }
}
