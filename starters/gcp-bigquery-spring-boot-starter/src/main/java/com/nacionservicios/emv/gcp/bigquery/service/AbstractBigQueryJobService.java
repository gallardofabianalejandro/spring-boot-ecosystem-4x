package com.nacionservicios.emv.gcp.bigquery.service;

import com.google.cloud.bigquery.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.util.StopWatch;
import org.springframework.util.StreamUtils;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Clase abstracta para ejecutar jobs de BigQuery con manejo de errores
 * y estadísticas automáticas. Proporciona métodos seguros para ejecutar
 * queries y procedures con parámetros nombrados.
 */
public abstract class AbstractBigQueryJobService {

    private static final Logger logger = LoggerFactory.getLogger(AbstractBigQueryJobService.class);

    protected final BigQuery bigquery;
    private final ResourceLoader resourceLoader;

    protected AbstractBigQueryJobService(BigQuery bigquery, ResourceLoader resourceLoader) {
        this.bigquery = bigquery;
        this.resourceLoader = resourceLoader;
    }

    /**
     * Ejecuta un job de BigQuery con una query template, reemplazos y parámetros.
     */
    protected final JobStatistics.QueryStatistics executeBigQueryJob(
            String jobName,
            String scriptPath,
            Map<String, String> templateReplacements,
            Map<String, QueryParameterValue> namedParameters) {

        logger.info("Iniciando job de BigQuery: [{}]", jobName);
        StopWatch stopWatch = new StopWatch(jobName);

        try {
            String queryTemplate = loadQueryFromFile(scriptPath);
            String finalQuery = replacePlaceholders(queryTemplate, templateReplacements);

            QueryJobConfiguration.Builder configBuilder = QueryJobConfiguration.newBuilder(finalQuery);
            if (namedParameters != null) {
                namedParameters.forEach(configBuilder::addNamedParameter);
            }

            logger.info("Ejecutando script para el job [{}]...", jobName);
            stopWatch.start();

            Job job = bigquery.create(JobInfo.newBuilder(configBuilder.build()).build()).waitFor();

            stopWatch.stop();

            if (job.getStatus().getError() != null) {
                logger.error("Error en el job [{}]: {}", jobName, job.getStatus().getError());
                throw new BigQueryJobException("El job de BigQuery '" + jobName + "' falló.");
            }

            JobStatistics.QueryStatistics stats = job.getStatistics();
            logJobStatistics(jobName, stats, stopWatch.getTotalTimeMillis());

            return stats;

        } catch (IOException | InterruptedException e) {
            if (stopWatch.isRunning()) stopWatch.stop();

            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }

            throw new BigQueryJobException("Falló la orquestación del job: " + jobName, e);
        }
    }

    /**
     * Ejecuta una stored procedure de BigQuery con parámetros nombrados.
     */
    protected void executeBigQueryProcedure(
            String jobName,
            String procedureName,
            LinkedHashMap<String, QueryParameterValue> namedParameters) {
        executeBigQueryProcedure(jobName, procedureName, namedParameters, null);
    }

    /**
     * Ejecuta una stored procedure con ID externo para rastreabilidad.
     */
    protected void executeBigQueryProcedure(
            String jobName,
            String procedureName,
            LinkedHashMap<String, QueryParameterValue> namedParameters,
            String externalJobId) {

        logger.info("Executing BigQuery Stored Procedure: {}", procedureName);

        String paramPlaceholders = namedParameters.keySet().stream()
                .map(key -> "@" + key)
                .collect(Collectors.joining(", "));
        String callStatement = String.format("CALL %s(%s)", procedureName, paramPlaceholders);

        QueryJobConfiguration.Builder queryConfigBuilder = QueryJobConfiguration.newBuilder(callStatement);
        namedParameters.forEach(queryConfigBuilder::addNamedParameter);
        QueryJobConfiguration queryConfig = queryConfigBuilder.build();

        try {
            String jobId = externalJobId != null ? externalJobId : generateJobId(jobName);
            JobId jobIdentifier = JobId.of(bigquery.getOptions().getProjectId(), jobId);
            Job job = bigquery.create(JobInfo.newBuilder(queryConfig).setJobId(jobIdentifier).build());

            logger.info("BigQuery job started for procedure call. Job ID: {}. Waiting for completion...",
                    job.getJobId().getJob());
            job = job.waitFor();

            if (job.getStatus().getError() != null) {
                logger.error("BigQuery job failed for procedure call: {}", job.getStatus().getError());
                throw new BigQueryJobException(
                        "BigQuery stored procedure '" + procedureName + "' failed: " + job.getStatus().getError());
            }
            logger.info("BigQuery Stored Procedure [{}] executed successfully.", procedureName);

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BigQueryJobException(
                    "BigQuery stored procedure '" + procedureName + "' execution was interrupted", e);
        }
    }

    /**
     * Genera un ID de job único para BigQuery.
     */
    protected String generateJobId(String jobName) {
        String sanitizedJobName = jobName.replaceAll("\\s+", "_").replaceAll("[^a-zA-Z0-9_-]", "");
        String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
        String uniqueId = UUID.randomUUID().toString().substring(0, 8);
        return String.format("%s-%s-%s", sanitizedJobName, timestamp, uniqueId);
    }

    private void logJobStatistics(String jobName, JobStatistics.QueryStatistics stats, long durationMillis) {
        long totalBytesProcessed = stats.getTotalBytesProcessed() == null ? 0 : stats.getTotalBytesProcessed();
        long totalBytesBilled = stats.getTotalBytesBilled() == null ? 0 : stats.getTotalBytesBilled();
        long numDmlAffectedRows = stats.getNumDmlAffectedRows() == null ? 0 : stats.getNumDmlAffectedRows();

        logger.info("OK Job [{}] completado con exito en {} ms.", jobName, durationMillis);
        logger.info("Estadisticas del Job [{}]:", jobName);
        logger.info("  - Filas afectadas por DML (INSERT/UPDATE): {}", numDmlAffectedRows);
        logger.info("  - Bytes Procesados: {} MB", totalBytesProcessed / (1024 * 1024));
        logger.info("  - Bytes Facturados: {} MB", totalBytesBilled / (1024 * 1024));
    }

    private String replacePlaceholders(String template, Map<String, String> replacements) {
        if (replacements == null) return template;
        for (Map.Entry<String, String> entry : replacements.entrySet()) {
            template = template.replace(entry.getKey(), entry.getValue());
        }
        return template;
    }

    private String loadQueryFromFile(String path) throws IOException {
        Resource resource = resourceLoader.getResource(path);
        try (InputStream inputStream = resource.getInputStream()) {
            return StreamUtils.copyToString(inputStream, StandardCharsets.UTF_8);
        }
    }

    /**
     * Excepción para fallos en jobs de BigQuery.
     */
    public static class BigQueryJobException extends RuntimeException {
        public BigQueryJobException(String message) {
            super(message);
        }

        public BigQueryJobException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
