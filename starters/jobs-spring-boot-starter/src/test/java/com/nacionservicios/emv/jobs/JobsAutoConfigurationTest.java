package com.nacionservicios.emv.jobs;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class JobsAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(JobsAutoConfiguration.class));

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
    void whenJdbcIsPresent_thenQueueAndRunnerAreRegistered() {
        runner.withUserConfiguration(Db.class).run(ctx -> {
            assertThat(ctx).hasSingleBean(JobQueue.class);
            assertThat(ctx).hasSingleBean(JobRunner.class);
        });
    }

    @Test
    void whenDisabled_thenNothingIsRegistered() {
        runner.withUserConfiguration(Db.class).withPropertyValues("app.infra.jobs.enabled=false")
                .run(ctx -> assertThat(ctx).doesNotHaveBean(JobQueue.class));
    }

    @Test
    void whenThereIsNoJdbc_thenItIsInert() {
        runner.run(ctx -> assertThat(ctx).doesNotHaveBean(JobQueue.class));
    }
}
