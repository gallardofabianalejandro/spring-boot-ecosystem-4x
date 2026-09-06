package com.nacionservicios.emv.gcp.bigquery.service;

import com.google.cloud.bigquery.*;
import com.nacionservicios.emv.gcp.bigquery.model.SortCriteria;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Clase base abstracta para repositorios de BigQuery.
 * Proporciona métodos comunes para construcción de queries, ejecución y mapeo de resultados.
 */
public abstract class AbstractBigQueryRepository {

    protected static final String AND = " AND ";
    protected static final String WHERE = " WHERE ";
    protected final Logger logger = LoggerFactory.getLogger(getClass());
    protected final BigQuery bigQuery;
    protected final String tableName;

    protected AbstractBigQueryRepository(BigQuery bigQuery, String tableName) {
        this.bigQuery = bigQuery;
        this.tableName = tableName;
    }

    /**
     * Construye una query SELECT con WHERE, ORDER BY, LIMIT/OFFSET.
     */
    protected QueryJobConfiguration buildDataQuery(
            List<String> conditions,
            Map<String, QueryParameterValue> params,
            SortCriteria sortCriteria,
            int page,
            int size) {

        StringBuilder sql = new StringBuilder("SELECT * FROM ").append(tableName);

        if (!conditions.isEmpty()) {
            sql.append(WHERE).append(String.join(AND, conditions));
        }

        sql.append(" ORDER BY ").append(sortCriteria.toOrderByClause());
        sql.append(" LIMIT @limit OFFSET @offset");

        params.put("limit", QueryParameterValue.int64(size));
        params.put("offset", QueryParameterValue.int64((long) page * size));

        logger.debug("[DEBUG_LOG] Built data query: {} with params: {}", sql, params.keySet());
        return QueryJobConfiguration.newBuilder(sql.toString()).setNamedParameters(params).build();
    }

    /**
     * Construye una query COUNT para paginación.
     */
    protected QueryJobConfiguration buildCountQuery(
            List<String> conditions,
            Map<String, QueryParameterValue> params) {

        StringBuilder sql = new StringBuilder("SELECT COUNT(*) as total_count FROM ").append(tableName);

        if (!conditions.isEmpty()) {
            sql.append(WHERE).append(String.join(AND, conditions));
        }

        logger.debug("[DEBUG_LOG] Built count query: {} with params: {}", sql, params.keySet());
        return QueryJobConfiguration.newBuilder(sql.toString()).setNamedParameters(params).build();
    }

    /**
     * Construye una query EXISTS para verificar presencia de datos.
     */
    protected QueryJobConfiguration buildExistsQuery(
            List<String> conditions,
            Map<String, QueryParameterValue> params) {

        StringBuilder sql = new StringBuilder("SELECT EXISTS(SELECT 1 FROM ").append(tableName);

        if (!conditions.isEmpty()) {
            sql.append(WHERE).append(String.join(AND, conditions));
        }
        sql.append(" LIMIT 1) as exists");

        logger.debug("[DEBUG_LOG] Built exists query: {} with params: {}", sql, params.keySet());
        return QueryJobConfiguration.newBuilder(sql.toString()).setNamedParameters(params).build();
    }

    /**
     * Ejecuta una query y espera completación.
     */
    protected TableResult executeQuery(QueryJobConfiguration queryConfig, String operation) {
        try {
            String jobId = generateJobId(operation);
            JobId jobIdentifier = JobId.of(bigQuery.getOptions().getProjectId(), jobId);
            Job job = bigQuery.create(JobInfo.newBuilder(queryConfig).setJobId(jobIdentifier).build());
            logger.info("[DEBUG_LOG] Started BigQuery job {} for operation: {}", jobId, operation);
            job = job.waitFor();
            if (job.getStatus().getError() != null) {
                String error = job.getStatus().getError().toString();
                logger.error("[DEBUG_LOG] BigQuery job failed: {}", error);
                throw new BigQueryOperationException("BigQuery job failed: " + error);
            }
            logger.info("[DEBUG_LOG] BigQuery job {} completed successfully", jobId);
            return job.getQueryResults();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BigQueryOperationException("Query execution was interrupted", e);
        }
    }

    /**
     * Extrae un valor String de una fila.
     */
    protected String getStringValue(FieldValueList row, String fieldName) {
        try {
            FieldValue value = row.get(fieldName);
            return value == null || value.isNull() ? null : value.getStringValue();
        } catch (RuntimeException ex) {
            logger.debug("[DEBUG_LOG] Safe read string failed for field '{}': {}", fieldName, ex.toString());
            return null;
        }
    }

    /**
     * Extrae un valor Integer de una fila.
     */
    protected Integer getIntegerValue(FieldValueList row, String fieldName) {
        try {
            FieldValue value = row.get(fieldName);
            return value == null || value.isNull() ? null : (int) value.getLongValue();
        } catch (RuntimeException ex) {
            logger.debug("[DEBUG_LOG] Safe read integer failed for field '{}': {}", fieldName, ex.toString());
            return null;
        }
    }

    /**
     * Extrae un valor Boolean de una fila.
     */
    protected Boolean getBooleanValue(FieldValueList row, String fieldName) {
        try {
            FieldValue value = row.get(fieldName);
            return value == null || value.isNull() ? null : value.getBooleanValue();
        } catch (RuntimeException ex) {
            logger.debug("[DEBUG_LOG] Safe read boolean failed for field '{}': {}", fieldName, ex.toString());
            return false;
        }
    }

    /**
     * Extrae un valor BigDecimal de una fila.
     */
    protected BigDecimal getBigDecimalValue(FieldValueList row, String fieldName) {
        try {
            FieldValue value = row.get(fieldName);
            return value == null || value.isNull() ? null : value.getNumericValue();
        } catch (RuntimeException ex) {
            logger.debug("[DEBUG_LOG] Safe read BigDecimal failed for field '{}': {}", fieldName, ex.toString());
            return null;
        }
    }

    /**
     * Extrae un valor LocalDateTime de una fila.
     */
    protected LocalDateTime getTimestampValue(FieldValueList row, String fieldName) {
        try {
            FieldValue value = row.get(fieldName);
            if (value == null || value.isNull()) return null;
            long microseconds = value.getTimestampValue();
            return LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(microseconds / 1000), ZoneOffset.UTC);
        } catch (RuntimeException ex) {
            logger.debug("[DEBUG_LOG] Safe read timestamp failed for field '{}': {}", fieldName, ex.toString());
            return null;
        }
    }

    /**
     * Extrae un valor LocalDate de una fila.
     */
    protected LocalDate getDateValue(FieldValueList row, String fieldName) {
        try {
            FieldValue value = row.get(fieldName);
            if (value == null || value.isNull()) return null;
            return LocalDate.parse(value.getStringValue());
        } catch (RuntimeException ex) {
            logger.debug("[DEBUG_LOG] Safe read date failed for field '{}': {}", fieldName, ex.toString());
            return null;
        }
    }

    /**
     * Genera un ID de job único.
     */
    protected String generateJobId(String operation) {
        return String.format("%s_%s_%s_%s",
                getClass().getSimpleName().replace("Repository", "").toLowerCase(),
                operation,
                System.currentTimeMillis(),
                UUID.randomUUID().toString().substring(0, 8));
    }

    /**
     * Verifica si una colección no está vacía.
     */
    protected boolean isNotEmpty(java.util.Collection<?> collection) {
        return collection != null && !collection.isEmpty();
    }

    /**
     * Crea un nuevo mapa de parámetros.
     */
    protected Map<String, QueryParameterValue> newParameterMap() {
        return new HashMap<>();
    }

    /**
     * Excepción para fallos en operaciones de BigQuery.
     */
    public static class BigQueryOperationException extends RuntimeException {
        public BigQueryOperationException(String message) {
            super(message);
        }

        public BigQueryOperationException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
