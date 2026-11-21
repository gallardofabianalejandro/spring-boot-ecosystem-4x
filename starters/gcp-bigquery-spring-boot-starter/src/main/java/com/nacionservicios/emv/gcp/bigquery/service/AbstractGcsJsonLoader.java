package com.nacionservicios.emv.gcp.bigquery.service;

import com.google.cloud.storage.Blob;
import com.google.cloud.storage.Storage;
import com.google.cloud.storage.StorageOptions;
import com.nacionservicios.emv.gcp.bigquery.model.GcsLocation;
import com.nacionservicios.emv.gcp.bigquery.model.LoadResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Clase abstracta para cargar archivos JSON desde Google Cloud Storage.
 * Utiliza virtual threads de Java 21, pattern matching y excepciones unchecked.
 * Proporciona API fluida con métodos seguros.
 */
public abstract class AbstractGcsJsonLoader implements AutoCloseable {

    private static final Logger logger = LoggerFactory.getLogger(AbstractGcsJsonLoader.class);

    private final ObjectMapper objectMapper;
    private final Storage storage;
    private final ExecutorService virtualThreadExecutor;

    protected AbstractGcsJsonLoader(ObjectMapper objectMapper) {
        this(objectMapper, StorageOptions.getDefaultInstance().getService());
    }

    /** Permite inyectar el cliente de Storage (tests, emulador o credenciales propias). */
    protected AbstractGcsJsonLoader(ObjectMapper objectMapper, Storage storage) {
        this.objectMapper = objectMapper;
        this.storage = storage;
        this.virtualThreadExecutor = Executors.newVirtualThreadPerTaskExecutor();
    }

    /**
     * Carga un objeto desde GCS usando ubicación fluida.
     */
    protected <T> T loadObject(GcsLocation location, Class<T> clazz) throws IOException {
        return loadObject(location.bucketName(), location.objectName(), clazz);
    }

    /**
     * Carga un objeto desde GCS.
     */
    protected <T> T loadObject(String bucketName, String objectName, Class<T> clazz) throws IOException {
        if (logger.isDebugEnabled()) {
            logger.debug("Cargando objeto desde GCS: {}", new GcsLocation(bucketName, objectName).toGsUri());
        }
        Optional<Blob> blobOptional = getBlob(bucketName, objectName);
        Blob blob = blobOptional.orElseThrow(() ->
                new GcsLoadException("Object not found at gs://" + bucketName + "/" + objectName));

        String content = new String(blob.getContent(), StandardCharsets.UTF_8);
        return objectMapper.readValue(content, clazz);
    }

    /**
     * Carga una lista desde GCS.
     */
    protected <T> List<T> loadList(String bucketName, String objectName, Class<T> elementType) throws IOException {
        logger.debug("Cargando lista desde GCS: gs://{}/{}", bucketName, objectName);

        Optional<Blob> blobOptional = getBlob(bucketName, objectName);
        Blob blob = blobOptional.orElseThrow(() ->
                new GcsLoadException("Object not found at gs://" + bucketName + "/" + objectName));

        String content = new String(blob.getContent(), StandardCharsets.UTF_8);
        return objectMapper.readValue(content,
                objectMapper.getTypeFactory().constructCollectionType(List.class, elementType));
    }

    /**
     * Carga usando TypeReference para tipos genéricos complejos.
     */
    protected <T> T load(String bucketName, String objectName, TypeReference<T> typeReference) throws IOException {
        logger.debug("Cargando objeto con TypeReference desde GCS: gs://{}/{}", bucketName, objectName);

        Optional<Blob> blobOptional = getBlob(bucketName, objectName);
        Blob blob = blobOptional.orElseThrow(() ->
                new GcsLoadException("Object not found at gs://" + bucketName + "/" + objectName));

        String content = new String(blob.getContent(), StandardCharsets.UTF_8);
        return objectMapper.readValue(content, typeReference);
    }

    /**
     * Versión safe que retorna Optional en lugar de lanzar excepciones.
     */
    protected <T> Optional<T> loadObjectSafe(String bucketName, String objectName, Class<T> clazz) {
        try {
            return Optional.of(loadObject(bucketName, objectName, clazz));
        } catch (Exception e) {
            logger.warn("Error al cargar objeto seguro desde GCS: gs://{}/{} - {}", bucketName, objectName, e.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Versión safe para listas.
     */
    protected <T> Optional<List<T>> loadListSafe(String bucketName, String objectName, Class<T> elementType) {
        try {
            return Optional.of(loadList(bucketName, objectName, elementType));
        } catch (Exception e) {
            logger.warn("Error al cargar lista segura desde GCS: gs://{}/{} - {}", bucketName, objectName, e.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Carga asíncrona usando virtual threads.
     */
    protected <T> CompletableFuture<Optional<T>> loadObjectAsync(String bucketName, String objectName, Class<T> clazz) {
        return CompletableFuture.supplyAsync(
                () -> loadObjectSafe(bucketName, objectName, clazz),
                virtualThreadExecutor
        );
    }

    /**
     * Carga asíncrona de lista usando virtual threads.
     */
    protected <T> CompletableFuture<Optional<List<T>>> loadListAsync(String bucketName, String objectName, Class<T> elementType) {
        return CompletableFuture.supplyAsync(
                () -> loadListSafe(bucketName, objectName, elementType),
                virtualThreadExecutor
        );
    }

    /**
     * Verifica si un objeto existe en GCS.
     */
    protected boolean exists(String bucketName, String objectName) {
        return getBlob(bucketName, objectName).isPresent();
    }

    /**
     * Obtiene información del blob si existe.
     */
    protected Optional<LoadResult<Void>> getBlobInfo(String bucketName, String objectName) {
        Optional<Blob> blobOptional = getBlob(bucketName, objectName);
        return blobOptional.map(blob -> LoadResult.of(null, blob.getSize(), blob.getContentType(), bucketName, objectName));
    }

    /**
     * API fluida para cargar con validación.
     */
    protected <T> Optional<T> loadAndValidate(String bucketName, String objectName, Class<T> clazz,
                                             java.util.function.Predicate<T> validator) {
        return loadObjectSafe(bucketName, objectName, clazz)
                .filter(validator);
    }

    /**
     * Carga condicional basada en el tipo de contenido.
     */
    protected <T> Optional<T> loadIfContentType(String bucketName, String objectName, Class<T> clazz,
                                               String expectedContentType) {
        Optional<Blob> blobOptional = getBlob(bucketName, objectName);
        return blobOptional
                .filter(blob -> expectedContentType.equals(blob.getContentType()))
                .flatMap(blob -> {
                    try {
                        String content = new String(blob.getContent(), StandardCharsets.UTF_8);
                        return Optional.of(objectMapper.readValue(content, clazz));
                    } catch (Exception e) {
                        logger.warn("Error al deserializar contenido: {}", e.getMessage());
                        return Optional.empty();
                    }
                });
    }

    private Optional<Blob> getBlob(String bucketName, String objectName) {
        try {
            Blob blob = storage.get(bucketName, objectName);
            return Optional.ofNullable(blob).filter(Blob::exists);
        } catch (Exception e) {
            logger.warn("Error al acceder al blob: gs://{}/{} - {}", bucketName, objectName, e.getMessage());
            return Optional.empty();
        }
    }

    @Override
    public void close() {
        logger.debug("Cerrando AbstractGcsJsonLoader y liberando recursos");
        if (!virtualThreadExecutor.isShutdown()) {
            virtualThreadExecutor.shutdown();
            logger.debug("ExecutorService de virtual threads cerrado");
        }
    }

    /**
     * Excepción para fallos en carga desde GCS.
     */
    public static class GcsLoadException extends RuntimeException {
        public GcsLoadException(String message) {
            super(message);
        }

        public GcsLoadException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
