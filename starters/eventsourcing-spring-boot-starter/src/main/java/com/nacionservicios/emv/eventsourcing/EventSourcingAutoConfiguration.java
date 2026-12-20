package com.nacionservicios.emv.eventsourcing;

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
import tools.jackson.databind.json.JsonMapper;

/** Inerte sin JdbcTemplate, gestor de transacciones y JsonMapper. */
@AutoConfiguration(afterName = {
        "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
        "org.springframework.boot.jdbc.autoconfigure.JdbcTemplateAutoConfiguration",
        "org.springframework.boot.jdbc.autoconfigure.DataSourceTransactionManagerAutoConfiguration",
        "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration",
        "org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration"})
@EnableConfigurationProperties(EventSourcingProperties.class)
@ConditionalOnClass({JdbcTemplate.class, DataSource.class, JsonMapper.class})
@ConditionalOnProperty(prefix = "app.infra.eventsourcing", name = "enabled", matchIfMissing = true)
public class EventSourcingAutoConfiguration {

    @Bean
    @ConditionalOnBean({JdbcTemplate.class, PlatformTransactionManager.class, JsonMapper.class})
    @ConditionalOnMissingBean
    EventStore eventStore(JdbcTemplate jdbc, PlatformTransactionManager txm, JsonMapper json,
            ObjectProvider<Clock> clock, ObjectProvider<EventType<?>> types) {
        return new EventStore(jdbc, new TransactionTemplate(txm), json, clock.getIfUnique(Clock::systemUTC),
                types.orderedStream().toList());
    }
}
