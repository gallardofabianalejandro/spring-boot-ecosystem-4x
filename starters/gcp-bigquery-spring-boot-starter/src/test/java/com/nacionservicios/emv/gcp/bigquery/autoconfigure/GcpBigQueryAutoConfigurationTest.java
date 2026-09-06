package com.nacionservicios.emv.gcp.bigquery.autoconfigure;

import com.google.cloud.bigquery.BigQuery;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

class GcpBigQueryAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(GcpBigQueryAutoConfiguration.class));

    @Test
    void whenEnabledByDefault_thenRegistersProperties() {
        contextRunner
                .withPropertyValues("app.infra.gcp.bigquery.projectId=test-project")
                .run(context -> assertThat(context).hasSingleBean(GcpBigQueryProperties.class));
    }

    @Test
    void whenDisabledByProperty_thenNoProperties() {
        contextRunner
                .withPropertyValues("app.infra.gcp.bigquery.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(GcpBigQueryProperties.class));
    }

    @Test
    void whenPropertiesProvided_thenBindsCorrectly() {
        contextRunner
                .withPropertyValues(
                        "app.infra.gcp.bigquery.enabled=true",
                        "app.infra.gcp.bigquery.projectId=my-project",
                        "app.infra.gcp.bigquery.dataset=my_dataset"
                )
                .run(context -> {
                    GcpBigQueryProperties props = context.getBean(GcpBigQueryProperties.class);
                    assertThat(props.enabled()).isTrue();
                    assertThat(props.projectId()).isEqualTo("my-project");
                    assertThat(props.dataset()).isEqualTo("my_dataset");
                });
    }

    @Test
    void timeoutsPropertyParsing() {
        contextRunner
                .withPropertyValues(
                        "app.infra.gcp.bigquery.projectId=test-project",
                        "app.infra.gcp.bigquery.configuration.connectTimeout=60000",
                        "app.infra.gcp.bigquery.configuration.readTimeout=60000"
                )
                .run(context -> {
                    GcpBigQueryProperties props = context.getBean(GcpBigQueryProperties.class);
                    assertThat(props.configuration().connectTimeout()).isEqualTo(60000);
                    assertThat(props.configuration().readTimeout()).isEqualTo(60000);
                });
    }
}
