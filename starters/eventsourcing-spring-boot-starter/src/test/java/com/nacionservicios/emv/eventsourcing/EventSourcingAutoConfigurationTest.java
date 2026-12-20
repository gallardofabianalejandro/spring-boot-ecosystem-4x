package com.nacionservicios.emv.eventsourcing;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import tools.jackson.databind.json.JsonMapper;

class EventSourcingAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(EventSourcingAutoConfiguration.class));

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

        @Bean
        JsonMapper jsonMapper() {
            return JsonMapper.builder().build();
        }
    }

    static class CustomStore extends EventStore {
        CustomStore() {
            super(null, null, null, null, java.util.List.of());
        }
    }

    @Test
    void whenJdbcAndJsonArePresent_thenTheStoreIsRegistered() {
        runner.withUserConfiguration(Db.class).run(ctx -> assertThat(ctx).hasSingleBean(EventStore.class));
    }

    @Test
    void whenDisabled_thenNothingIsRegistered() {
        runner.withUserConfiguration(Db.class).withPropertyValues("app.infra.eventsourcing.enabled=false")
                .run(ctx -> assertThat(ctx).doesNotHaveBean(EventStore.class));
    }

    @Test
    void whenThereIsNoJdbc_thenItIsInert() {
        runner.run(ctx -> assertThat(ctx).doesNotHaveBean(EventStore.class));
    }

    @Test
    void whenTheServiceDefinesItsOwnStore_thenItIsRespected() {
        runner.withUserConfiguration(Db.class).withBean(EventStore.class, CustomStore::new)
                .run(ctx -> assertThat(ctx.getBean(EventStore.class)).isInstanceOf(CustomStore.class));
    }
}
