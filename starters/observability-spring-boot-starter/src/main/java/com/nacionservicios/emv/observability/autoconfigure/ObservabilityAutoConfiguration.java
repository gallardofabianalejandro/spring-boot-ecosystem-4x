package com.nacionservicios.emv.observability.autoconfigure;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tag;
import io.micrometer.core.instrument.config.MeterFilter;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.micrometer.metrics.autoconfigure.MeterRegistryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

import java.util.List;

/**
 * Las probes de liveness/readiness ya las trae {@code spring-boot-starter-actuator}
 * con {@code management.endpoint.health.probes.enabled=true} (ver README) -- no
 * hace falta un {@code @Bean} explicito para eso, solo tener actuator en el
 * classpath del consumidor. Este starter aporta el tageo de metricas por
 * {@code spring.application.name}.
 *
 * <p>La condicion de classpath apunta a {@link MeterRegistryCustomizer} (aportado
 * por {@code spring-boot-micrometer-metrics}, transitivo de actuator/opentelemetry
 * -- ambos optional) y no a {@code MeterRegistry} (dependencia obligatoria de este
 * starter, siempre presente): mismo riesgo de {@code NoClassDefFoundError} que el
 * de {@code Tracer} en {@code error-handling-spring-boot-starter} si se condiciona
 * sobre una clase que siempre esta en el classpath.
 */
@AutoConfiguration
@EnableConfigurationProperties(ObservabilityProperties.class)
@ConditionalOnProperty(prefix = "app.infra.observability", name = "enabled", matchIfMissing = true)
public class ObservabilityAutoConfiguration {

    @Bean
    @ConditionalOnClass(MeterRegistryCustomizer.class)
    @ConditionalOnMissingBean(name = "applicationTagsMeterRegistryCustomizer")
    public MeterRegistryCustomizer<MeterRegistry> applicationTagsMeterRegistryCustomizer(Environment env) {
        String applicationName = env.getProperty("spring.application.name", "unknown");
        return registry -> registry.config()
                .meterFilter(MeterFilter.commonTags(List.of(Tag.of("application", applicationName))));
    }
}
