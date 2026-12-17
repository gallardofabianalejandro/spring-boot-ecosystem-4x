package com.nacionservicios.emv.jobs;

import java.time.Clock;
import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Inerte sin JdbcTemplate ni gestor de transacciones. Los tipos de trabajo se declaran como beans {@link JobHandler}. */
@AutoConfiguration(afterName = {
        "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
        "org.springframework.boot.jdbc.autoconfigure.JdbcTemplateAutoConfiguration",
        "org.springframework.boot.jdbc.autoconfigure.DataSourceTransactionManagerAutoConfiguration",
        "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration"})
@EnableConfigurationProperties(JobProperties.class)
@ConditionalOnClass({JdbcTemplate.class, DataSource.class})
@ConditionalOnProperty(prefix = "app.infra.jobs", name = "enabled", matchIfMissing = true)
public class JobsAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    Clock jobsClock() {
        return Clock.systemUTC();
    }

    @Bean
    @ConditionalOnBean({JdbcTemplate.class, PlatformTransactionManager.class})
    @ConditionalOnMissingBean
    JobQueue jobQueue(JdbcTemplate jdbc, PlatformTransactionManager txm, JobProperties props, Clock clock,
            ObjectProvider<JobHandler> handlers) {
        return new JobQueue(jdbc, new TransactionTemplate(txm), props, clock, handlers.orderedStream().toList());
    }

    @Bean
    @ConditionalOnBean(JobQueue.class)
    @ConditionalOnMissingBean
    JobRunner jobRunner(JobQueue queue, JobProperties props) {
        return new JobRunner(queue, props.pollInterval());
    }
}
