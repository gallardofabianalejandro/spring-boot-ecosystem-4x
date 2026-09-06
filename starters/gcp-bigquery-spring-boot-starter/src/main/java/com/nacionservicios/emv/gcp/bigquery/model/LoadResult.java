package com.nacionservicios.emv.gcp.bigquery.model;

/**
 * Record que representa el resultado de una carga desde GCS con metadatos.
 * Proporciona información adicional sobre el objeto cargado.
 */
public record LoadResult<T>(T data, long size, String contentType, String bucketName, String objectName) {

    /**
     * Crea una URI completa de GCS para este resultado.
     */
    public String toGsUri() {
        return "gs://" + bucketName + "/" + objectName;
    }

    /**
     * Verifica si el resultado contiene datos.
     */
    public boolean hasData() {
        return data != null;
    }

    /**
     * Verifica si el resultado tiene un tipo de contenido.
     */
    public boolean hasContentType() {
        return contentType != null && !contentType.trim().isEmpty();
    }

    /**
     * Factory method para crear un resultado vacío.
     */
    public static <T> LoadResult<T> empty(String bucketName, String objectName) {
        return new LoadResult<>(null, 0L, null, bucketName, objectName);
    }

    /**
     * Factory method para crear un resultado con datos.
     */
    public static <T> LoadResult<T> of(T data, long size, String contentType, String bucketName, String objectName) {
        return new LoadResult<>(data, size, contentType, bucketName, objectName);
    }
}
