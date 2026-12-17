package com.nacionservicios.emv.webhook;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class WebhookAutoConfigurationTest {

    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(WebhookAutoConfiguration.class));

    @Configuration
    static class Db {
        @Bean
        DriverManagerDataSource dataSource() {
            return new DriverManagerDataSource("jdbc:postgresql://localhost:1/x", "u", "p");
        }

        @Bean
        JdbcTemplate jdbcTemplate(DriverManagerDataSource ds) {
            return new JdbcTemplate(ds);
        }

        @Bean
        DataSourceTransactionManager transactionManager(DriverManagerDataSource ds) {
            return new DataSourceTransactionManager(ds);
        }
    }

    @Test
    void whenAProviderIsConfigured_thenInboxVerifierAndControllerAreRegistered() {
        runner.withUserConfiguration(Db.class).withPropertyValues("app.infra.webhook.providers.pagos.secret=s").run(ctx -> {
            assertThat(ctx).hasSingleBean(WebhookInbox.class);
            assertThat(ctx).hasSingleBean(WebhookVerifier.class);
            assertThat(ctx).hasSingleBean(WebhookController.class);
        });
    }

    @Test
    void whenNoProviderIsConfigured_thenNoEndpointIsExposed() {
        runner.withUserConfiguration(Db.class).run(ctx -> assertThat(ctx).doesNotHaveBean(WebhookController.class));
    }

    @Test
    void whenDisabled_thenNothingIsRegistered() {
        runner.withUserConfiguration(Db.class)
                .withPropertyValues("app.infra.webhook.enabled=false", "app.infra.webhook.providers.pagos.secret=s")
                .run(ctx -> assertThat(ctx).doesNotHaveBean(WebhookController.class));
    }
}
