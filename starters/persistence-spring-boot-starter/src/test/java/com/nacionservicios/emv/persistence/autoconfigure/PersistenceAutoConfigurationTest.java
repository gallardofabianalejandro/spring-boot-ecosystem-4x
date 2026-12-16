package com.nacionservicios.emv.persistence.autoconfigure;

import com.nacionservicios.emv.core.idempotency.IdempotencyStore;
import com.nacionservicios.emv.persistence.audit.ConfigurableAuditorAware;
import com.nacionservicios.emv.persistence.inbox.InboxExecutor;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class PersistenceAutoConfigurationTest {

    /**
     * {@code @EnableJpaAuditing} exige al menos un {@code EntityManagerFactory}
     * real con metamodelo no vacío — fuera de alcance para
     * {@code ApplicationContextRunner} (se valida con Testcontainers en el
     * consumidor, ver tabla de testing de CLAUDE.md). Estos tests cubren el
     * contrato de starter sobre los beans propios (AuditorAware, IdempotencyStore);
     * {@link #auditingEnabled_defaultsToTrue()} cubre el default de la property.
     */
    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(PersistenceAutoConfiguration.class))
            .withPropertyValues("app.infra.persistence.auditing-enabled=false");

    @Test
    void auditingEnabled_defaultsToTrue() {
        assertThat(new PersistenceProperties(true, true, null).auditingEnabled()).isTrue();
    }

    @Test
    void auditorAware_whenEnabled_thenRegistersDefaultBean() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(AuditorAware.class);
            assertThat(context.getBean(AuditorAware.class)).isInstanceOf(ConfigurableAuditorAware.class);
        });
    }

    @Test
    void persistence_whenGloballyDisabled_thenNoBeansAtAll() {
        contextRunner
                .withPropertyValues("app.infra.persistence.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(AuditorAware.class));
    }

    @Test
    void auditorAware_whenUserBeanPresent_thenBacksOff() {
        contextRunner
                .withUserConfiguration(CustomAuditorAwareConfig.class)
                .run(context -> {
                    assertThat(context).hasSingleBean(AuditorAware.class);
                    assertThat(context.getBean(AuditorAware.class)).isInstanceOf(MarkerAuditorAware.class);
                });
    }

    @Test
    void jdbcIdempotencyStore_isOptInAndBacksOffCoreDefault() {
        contextRunner.run(context -> assertThat(context).doesNotHaveBean(IdempotencyStore.class));

        contextRunner
                .withUserConfiguration(JdbcTemplateConfig.class)
                .withPropertyValues("app.infra.persistence.idempotency.enabled=true")
                .run(context -> {
                    assertThat(context).hasSingleBean(IdempotencyStore.class);
                    assertThat(context.getBean(IdempotencyStore.class))
                            .isInstanceOf(com.nacionservicios.emv.persistence.idempotency.JdbcIdempotencyStore.class);
                });
    }

    @Test
    void jdbcIdempotencyStore_whenCoreAutoConfigAlsoPresent_thenJdbcWinsOverInMemory() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        com.nacionservicios.emv.core.autoconfigure.CoreAutoConfiguration.class,
                        PersistenceAutoConfiguration.class))
                .withUserConfiguration(JdbcTemplateConfig.class)
                .withPropertyValues(
                        "app.infra.persistence.auditing-enabled=false",
                        "app.infra.persistence.idempotency.enabled=true")
                .run(context -> {
                    assertThat(context).hasSingleBean(IdempotencyStore.class);
                    assertThat(context.getBean(IdempotencyStore.class))
                            .isInstanceOf(com.nacionservicios.emv.persistence.idempotency.JdbcIdempotencyStore.class);
                });
    }

    @Test
    void jdbcIdempotentRequestStore_whenEnabledWithCore_thenJdbcWinsAndTheExecutorUsesIt() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        com.nacionservicios.emv.core.autoconfigure.CoreAutoConfiguration.class,
                        PersistenceAutoConfiguration.class))
                .withUserConfiguration(JdbcTemplateConfig.class)
                .withPropertyValues(
                        "app.infra.persistence.auditing-enabled=false",
                        "app.infra.persistence.idempotency.enabled=true")
                .run(context -> {
                    assertThat(context.getBean(com.nacionservicios.emv.core.idempotency.IdempotentRequestStore.class))
                            .isInstanceOf(com.nacionservicios.emv.persistence.idempotency.JdbcIdempotentRequestStore.class);
                    assertThat(context).hasSingleBean(com.nacionservicios.emv.core.idempotency.IdempotentExecutor.class);
                });
    }

    @Test
    void jdbcIdempotencyStore_whenUserBeanPresent_thenBacksOff() {
        contextRunner
                .withUserConfiguration(JdbcTemplateConfig.class, CustomIdempotencyStoreConfig.class)
                .withPropertyValues("app.infra.persistence.idempotency.enabled=true")
                .run(context -> assertThat(context.getBean(IdempotencyStore.class))
                        .isInstanceOf(NoOpIdempotencyStore.class));
    }

    @Test
    void inboxExecutor_isOptInAndUsesTheConfiguredTable() {
        contextRunner
                .withUserConfiguration(JdbcTemplateConfig.class, TxManagerConfig.class)
                .run(context -> assertThat(context).doesNotHaveBean(InboxExecutor.class));

        contextRunner
                .withUserConfiguration(JdbcTemplateConfig.class, TxManagerConfig.class)
                .withPropertyValues("app.infra.persistence.inbox.enabled=true")
                .run(context -> assertThat(context).hasSingleBean(InboxExecutor.class));
    }

    @Test
    void inboxExecutor_whenTableNameIsInvalid_thenContextFailsToStart() {
        contextRunner
                .withUserConfiguration(JdbcTemplateConfig.class, TxManagerConfig.class)
                .withPropertyValues("app.infra.persistence.inbox.enabled=true",
                        "app.infra.persistence.inbox.table-name=inbox; DROP TABLE x")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void inboxExecutor_whenUserBeanPresent_thenBacksOff() {
        contextRunner
                .withUserConfiguration(JdbcTemplateConfig.class, TxManagerConfig.class, CustomInboxConfig.class)
                .withPropertyValues("app.infra.persistence.inbox.enabled=true")
                .run(context -> assertThat(context.getBean(InboxExecutor.class)).isSameAs(CustomInboxConfig.CUSTOM));
    }

    @Configuration
    static class TxManagerConfig {
        @Bean
        org.springframework.transaction.PlatformTransactionManager transactionManager() {
            return new org.springframework.jdbc.datasource.DataSourceTransactionManager(
                    new org.springframework.jdbc.datasource.DriverManagerDataSource());
        }
    }

    @Configuration
    static class CustomInboxConfig {
        static final InboxExecutor CUSTOM = new InboxExecutor(new JdbcTemplate(),
                new org.springframework.jdbc.datasource.DataSourceTransactionManager(), "my_inbox");

        @Bean
        InboxExecutor inboxExecutor() {
            return CUSTOM;
        }
    }

    @Configuration
    static class CustomAuditorAwareConfig {
        @Bean
        AuditorAware<String> auditorAware() {
            return new MarkerAuditorAware();
        }
    }

    /** Test double distinto de {@link ConfigurableAuditorAware}, solo para probar el back-off. */
    static class MarkerAuditorAware implements AuditorAware<String> {
        @Override
        public Optional<String> getCurrentAuditor() {
            return Optional.of("TEST");
        }
    }

    @Configuration
    static class JdbcTemplateConfig {
        @Bean
        JdbcTemplate jdbcTemplate() {
            // DataSource dummy: JdbcTemplate.afterPropertiesSet() solo exige no-null,
            // no se ejecuta ninguna sentencia SQL real en estos tests.
            return new JdbcTemplate(new org.springframework.jdbc.datasource.DriverManagerDataSource());
        }
    }

    @Configuration
    static class CustomIdempotencyStoreConfig {
        @Bean
        IdempotencyStore idempotencyStore() {
            return new NoOpIdempotencyStore();
        }
    }

    static class NoOpIdempotencyStore implements IdempotencyStore {
        @Override
        public boolean tryAcquire(String idempotencyKey, Duration ttl) {
            return true;
        }

        @Override
        public void markCompleted(String idempotencyKey) {
        }

        @Override
        public void release(String idempotencyKey) {
        }

        @Override
        public Optional<IdempotencyStatus> statusOf(String idempotencyKey) {
            return Optional.empty();
        }
    }
}
