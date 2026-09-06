package com.nacionservicios.emv.gcp.bigquery.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Propiedades del starter de BigQuery, prefijo unificado {@code app.infra.gcp}.
 */
@ConfigurationProperties(prefix = "app.infra.gcp.bigquery")
public record GcpBigQueryProperties(
        @DefaultValue("true") boolean enabled,
        String projectId,
        String dataset,
        Configuration configuration
) {

    public record Configuration(
            @DefaultValue("30000") int connectTimeout,
            @DefaultValue("30000") int readTimeout
    ) {
    }
}
