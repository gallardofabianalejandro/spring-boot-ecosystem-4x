package com.nacionservicios.emv.saga;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Gauges y health de sagas: van despues de {@link SagaAutoConfiguration} porque dependen del orquestador ya creado. */
@AutoConfiguration(after = SagaAutoConfiguration.class)
public class SagaOperationsAutoConfiguration {

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(MeterRegistry.class)
    static class Gauges {

        @Bean
        @ConditionalOnBean({MeterRegistry.class, SagaOrchestrator.class})
        @ConditionalOnMissingBean
        SagaGauges sagaGauges(SagaOrchestrator orchestrator) {
            return new SagaGauges(orchestrator);
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(HealthIndicator.class)
    static class Health {

        @Bean
        @ConditionalOnBean(SagaOrchestrator.class)
        @ConditionalOnMissingBean
        SagaHealthIndicator sagaHealthIndicator(SagaOrchestrator orchestrator, SagaProperties props) {
            return new SagaHealthIndicator(orchestrator, props.maxStuck());
        }
    }
}
