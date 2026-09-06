package com.nacionservicios.emv.gcp.bigquery.model;

/**
 * Record que representa la ubicación de un objeto en Google Cloud Storage.
 * Proporciona una representación fluida y segura de rutas GCS.
 */
public record GcsLocation(String bucketName, String objectName) {

    /**
     * Crea una URI completa de GCS (gs://bucket/object).
     */
    public String toGsUri() {
        return "gs://" + bucketName + "/" + objectName;
    }

    /**
     * Valida que los campos no sean nulos o vacíos.
     */
    public GcsLocation {
        if (bucketName == null || bucketName.trim().isEmpty()) {
            throw new IllegalArgumentException("bucketName no puede ser nulo o vacío");
        }
        if (objectName == null || objectName.trim().isEmpty()) {
            throw new IllegalArgumentException("objectName no puede ser nulo o vacío");
        }
    }

    /**
     * Factory method para crear desde una URI completa.
     */
    public static GcsLocation fromGsUri(String gsUri) {
        if (gsUri == null || !gsUri.startsWith("gs://")) {
            throw new IllegalArgumentException("URI debe comenzar con gs://");
        }
        String[] parts = gsUri.substring(5).split("/", 2);
        if (parts.length != 2) {
            throw new IllegalArgumentException("URI debe tener formato gs://bucket/object");
        }
        return new GcsLocation(parts[0], parts[1]);
    }
}
