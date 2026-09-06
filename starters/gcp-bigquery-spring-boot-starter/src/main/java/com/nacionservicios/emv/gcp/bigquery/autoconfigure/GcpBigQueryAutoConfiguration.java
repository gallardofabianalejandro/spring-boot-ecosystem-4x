package com.nacionservicios.emv.gcp.bigquery.autoconfigure;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

import com.google.cloud.bigquery.BigQuery;
import com.google.cloud.bigquery.BigQueryOptions;

/**
 * Auto-configuración del starter de GCP BigQuery.
 * Cumple el contrato de starter completo: {@code @ConditionalOnClass},
 * {@code @ConditionalOnProperty}, {@code @ConditionalOnMissingBean}.
 *
 * <p>Registra un bean {@link BigQuery} si no existe y si están habilitadas
 * las propiedades {@code app.infra.gcp.bigquery.enabled=true} (default).
 */
@AutoConfiguration
@EnableConfigurationProperties(GcpBigQueryProperties.class)
@ConditionalOnClass(BigQuery.class)
@ConditionalOnProperty(prefix = "app.infra.gcp.bigquery", name = "enabled", matchIfMissing = true)
public class GcpBigQueryAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(BigQuery.class)
    public BigQuery bigQuery(GcpBigQueryProperties properties) {
        BigQueryOptions.Builder builder = BigQueryOptions.newBuilder();

        if (properties.projectId() != null && !properties.projectId().isEmpty()) {
            builder.setProjectId(properties.projectId());
        }

        return builder.build().getService();
    }
}
