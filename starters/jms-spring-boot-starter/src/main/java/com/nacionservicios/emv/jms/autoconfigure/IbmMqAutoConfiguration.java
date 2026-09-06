package com.nacionservicios.emv.jms.autoconfigure;

import com.nacionservicios.emv.jms.idempotency.IdempotentJmsMessageSupport;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * Rama IBM MQ (JMS), independiente de {@link RabbitAutoConfiguration}. Se
 * condiciona por nombre de clase (no {@code .class}) porque
 * {@code com.ibm.mq.jakarta.client} es una dependencia optional: referenciar
 * la clase directo rompería la compilacion de un consumidor sin ese jar.
 *
 * <p>La conexion (host, puerto, canal, queue manager) se configura con las
 * properties estandar {@code spring.jms.*} y las propias de IBM MQ que el
 * consumidor complete — este starter no las declara, solo aporta el gate y
 * el helper de idempotencia.
 */
@AutoConfiguration
@EnableConfigurationProperties(JmsPlatformProperties.class)
@ConditionalOnClass(name = "com.ibm.mq.jakarta.jms.MQConnectionFactory")
@ConditionalOnProperty(prefix = "app.infra.jms.ibm-mq", name = "enabled", matchIfMissing = false)
public class IbmMqAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(IdempotentJmsMessageSupport.class)
    public IdempotentJmsMessageSupport idempotentJmsMessageSupport() {
        return new IdempotentJmsMessageSupport();
    }
}
