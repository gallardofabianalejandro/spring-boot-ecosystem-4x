package com.nacionservicios.emv.persistence.autoconfigure;

import com.nacionservicios.emv.core.idempotency.IdempotencyStore;
import com.nacionservicios.emv.persistence.audit.ConfigurableAuditorAware;
import com.nacionservicios.emv.persistence.idempotency.JdbcIdempotencyStore;
import com.nacionservicios.emv.persistence.idempotency.JdbcIdempotentRequestStore;
import com.nacionservicios.emv.persistence.inbox.InboxExecutor;
import jakarta.persistence.EntityManagerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Inerte sin JPA en el classpath ({@code @ConditionalOnClass(EntityManagerFactory.class)}).
 * La auditoria ({@code @EnableJpaAuditing}) se registra en una
 * {@code @Configuration} anidada, condicionada por separado — permite apagar
 * solo la auditoria sin perder el {@link IdempotencyStore} JDBC.
 */
@AutoConfiguration(
        afterName = "org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration",
        // Antes que el core: su IdempotencyStore en memoria se registra solo si no hay otro, asi que el JDBC (opt-in)
        // tiene que estar definido primero o nunca gana.
        beforeName = "com.nacionservicios.emv.core.autoconfigure.CoreAutoConfiguration")
@EnableConfigurationProperties(PersistenceProperties.class)
@ConditionalOnClass(EntityManagerFactory.class)
@ConditionalOnProperty(prefix = "app.infra.persistence", name = "enabled", matchIfMissing = true)
public class PersistenceAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(AuditorAware.class)
    public AuditorAware<String> auditorAware(@Value("${spring.application.name:unknown-service}") String applicationName) {
        return new ConfigurableAuditorAware(applicationName);
    }

    @Bean
    @ConditionalOnClass(JdbcTemplate.class)
    @ConditionalOnMissingBean(IdempotencyStore.class)
    @ConditionalOnProperty(prefix = "app.infra.persistence.idempotency", name = "enabled", havingValue = "true")
    public IdempotencyStore jdbcIdempotencyStore(
            JdbcTemplate jdbcTemplate,
            @Value("${app.infra.persistence.idempotency.table-name:idempotency_keys}") String tableName) {
        return new JdbcIdempotencyStore(jdbcTemplate, tableName);
    }

    @Bean
    @ConditionalOnClass(JdbcTemplate.class)
    @ConditionalOnMissingBean(com.nacionservicios.emv.core.idempotency.IdempotentRequestStore.class)
    @ConditionalOnProperty(prefix = "app.infra.persistence.idempotency", name = "enabled", havingValue = "true")
    public com.nacionservicios.emv.core.idempotency.IdempotentRequestStore jdbcIdempotentRequestStore(JdbcTemplate jdbcTemplate,
            @Value("${app.infra.persistence.idempotency.requests-table-name:idempotent_requests}") String tableName) {
        return new JdbcIdempotentRequestStore(jdbcTemplate, tableName, java.time.Clock.systemUTC());
    }

    /** Consumidor idempotente: marca y efecto en una transaccion (opt-in con app.infra.persistence.inbox.enabled=true). */
    @Bean
    @ConditionalOnClass({JdbcTemplate.class, PlatformTransactionManager.class})
    @ConditionalOnMissingBean(InboxExecutor.class)
    @ConditionalOnProperty(prefix = "app.infra.persistence.inbox", name = "enabled", havingValue = "true")
    public InboxExecutor inboxExecutor(JdbcTemplate jdbcTemplate, PlatformTransactionManager transactionManager,
            @Value("${app.infra.persistence.inbox.table-name:inbox}") String tableName) {
        return new InboxExecutor(jdbcTemplate, transactionManager, tableName);
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(prefix = "app.infra.persistence", name = "auditing-enabled", matchIfMissing = true)
    @EnableJpaAuditing
    static class JpaAuditingConfiguration {
    }
}
