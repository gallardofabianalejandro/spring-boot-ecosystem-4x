package com.nacionservicios.emv.jms.autoconfigure;

import com.nacionservicios.emv.jms.idempotency.IdempotentRabbitMessageSupport;
import com.nacionservicios.emv.jms.outbox.RabbitConfirmsCheck;
import com.nacionservicios.emv.jms.outbox.RabbitOutboxSink;
import com.nacionservicios.emv.outbox.OutboxSink;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Configuration;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * Rama RabbitMQ (AMQP), independiente de {@link IbmMqAutoConfiguration}.
 * Dead-letter exchange/queue queda a cargo del consumidor via
 * {@code spring.rabbitmq.*} y los args estandar de Rabbit
 * ({@code x-dead-letter-exchange}); este starter solo aporta el gate y el
 * helper de idempotencia.
 */
@AutoConfiguration(
        afterName = "org.springframework.boot.rabbitmq.autoconfigure.RabbitAutoConfiguration",
        beforeName = "com.nacionservicios.emv.outbox.OutboxAutoConfiguration")
@EnableConfigurationProperties(JmsPlatformProperties.class)
@ConditionalOnClass(RabbitTemplate.class)
@ConditionalOnProperty(prefix = "app.infra.jms.rabbit", name = "enabled", matchIfMissing = false)
public class RabbitAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(IdempotentRabbitMessageSupport.class)
    public IdempotentRabbitMessageSupport idempotentRabbitMessageSupport() {
        return new IdempotentRabbitMessageSupport();
    }

    /** El outbox (starter opcional) publica a un exchange de Rabbit con app.infra.jms.rabbit.outbox.enabled=true. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(OutboxSink.class)
    @ConditionalOnProperty(prefix = "app.infra.jms.rabbit.outbox", name = "enabled", havingValue = "true")
    static class OutboxSinkConfiguration {

        @Bean
        @ConditionalOnBean(RabbitTemplate.class)
        @ConditionalOnMissingBean(OutboxSink.class)
        OutboxSink rabbitOutboxSink(RabbitTemplate template,
                @Value("${spring.application.name:unknown-service}") String application,
                @Value("${app.infra.jms.rabbit.outbox.wait-for-confirms:true}") boolean waitForConfirms) {
            if (waitForConfirms) {
                RabbitConfirmsCheck.verify(template);
            }
            return new RabbitOutboxSink(template, "/" + application, waitForConfirms, Duration.ofSeconds(10));
        }
    }
}
