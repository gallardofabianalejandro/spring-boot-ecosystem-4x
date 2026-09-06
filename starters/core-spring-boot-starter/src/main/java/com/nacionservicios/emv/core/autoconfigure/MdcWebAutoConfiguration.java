package com.nacionservicios.emv.core.autoconfigure;

import com.nacionservicios.emv.core.mdc.MdcCorrelationIdFilter;
import jakarta.servlet.Filter;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;

/**
 * Registrada por separado de {@link CoreAutoConfiguration} en
 * {@code AutoConfiguration.imports} para que su condición
 * {@code @ConditionalOnWebApplication} se evalúe de forma independiente —
 * un worker de Kafka sin servlet container sigue teniendo idempotencia y
 * graceful shutdown sin cargar esta clase.
 */
@AutoConfiguration(after = CoreAutoConfiguration.class)
@EnableConfigurationProperties(CoreProperties.class)
@ConditionalOnWebApplication
@ConditionalOnClass(Filter.class)
@ConditionalOnProperty(prefix = "app.infra.core.mdc", name = "enabled", matchIfMissing = true)
public class MdcWebAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(MdcCorrelationIdFilter.class)
    public FilterRegistrationBean<MdcCorrelationIdFilter> mdcCorrelationIdFilterRegistration() {
        var registration = new FilterRegistrationBean<>(new MdcCorrelationIdFilter());
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        registration.addUrlPatterns("/*");
        registration.setName("mdcCorrelationIdFilter");
        return registration;
    }
}
