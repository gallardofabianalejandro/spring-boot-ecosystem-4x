package com.nacionservicios.emv.webhook;

import java.time.Clock;
import javax.sql.DataSource;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionOutcome;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.condition.SpringBootCondition;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Sin proveedores configurados no expone ningun endpoint. */
@AutoConfiguration(afterName = {
        "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
        "org.springframework.boot.jdbc.autoconfigure.JdbcTemplateAutoConfiguration",
        "org.springframework.boot.jdbc.autoconfigure.DataSourceTransactionManagerAutoConfiguration",
        "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration"})
@EnableConfigurationProperties(WebhookProperties.class)
@ConditionalOnClass({JdbcTemplate.class, DataSource.class})
@ConditionalOnProperty(prefix = "app.infra.webhook", name = "enabled", matchIfMissing = true)
public class WebhookAutoConfiguration {

    static class HasProviders extends SpringBootCondition {
        @Override
        public ConditionOutcome getMatchOutcome(ConditionContext context, AnnotatedTypeMetadata metadata) {
            var providers = Binder.get(context.getEnvironment())
                    .bind("app.infra.webhook.providers", Bindable.mapOf(String.class, Object.class)).orElse(java.util.Map.of());
            return providers.isEmpty() ? ConditionOutcome.noMatch("sin proveedores de webhook") : ConditionOutcome.match();
        }
    }

    @Bean
    @ConditionalOnMissingBean
    Clock webhookClock() {
        return Clock.systemUTC();
    }

    @Bean
    @ConditionalOnMissingBean
    WebhookVerifier webhookVerifier(Clock clock) {
        return new WebhookVerifier(clock);
    }

    @Bean
    @ConditionalOnBean({JdbcTemplate.class, PlatformTransactionManager.class})
    @ConditionalOnMissingBean
    WebhookInbox webhookInbox(JdbcTemplate jdbc, PlatformTransactionManager txm, Clock clock) {
        return new WebhookInbox(jdbc, new TransactionTemplate(txm), clock);
    }

    @Bean
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @ConditionalOnBean(WebhookInbox.class)
    @Conditional(HasProviders.class)
    @ConditionalOnMissingBean
    WebhookController webhookController(WebhookProperties props, WebhookVerifier verifier, WebhookInbox inbox) {
        return new WebhookController(props, verifier, inbox);
    }
}
