package com.nacionservicios.emv.jms.autoconfigure;

import com.nacionservicios.emv.jms.idempotency.IdempotentRabbitMessageSupport;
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
@AutoConfiguration
@EnableConfigurationProperties(JmsPlatformProperties.class)
@ConditionalOnClass(RabbitTemplate.class)
@ConditionalOnProperty(prefix = "app.infra.jms.rabbit", name = "enabled", matchIfMissing = false)
public class RabbitAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(IdempotentRabbitMessageSupport.class)
    public IdempotentRabbitMessageSupport idempotentRabbitMessageSupport() {
        return new IdempotentRabbitMessageSupport();
    }
}
