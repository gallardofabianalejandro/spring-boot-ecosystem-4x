package com.nacionservicios.emv.httpaudit.autoconfigure;

import com.nacionservicios.emv.httpaudit.core.RequestAuditFilter;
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
 * Port de {@code AuditAutoConfiguration} 3.x. Fix respecto del original: se
 * agrega {@code @ConditionalOnMissingBean} al bean del filtro (faltaba, un
 * consumidor no podia reemplazarlo).
 */
@AutoConfiguration
@ConditionalOnWebApplication
@ConditionalOnClass(RequestAuditFilter.class)
@ConditionalOnProperty(prefix = "app.infra.httpaudit", name = "enabled", matchIfMissing = true)
@EnableConfigurationProperties(AuditProperties.class)
public class AuditAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(RequestAuditFilter.class)
    public FilterRegistrationBean<RequestAuditFilter> auditFilterRegistration(AuditProperties properties) {
        var filter = new RequestAuditFilter(properties.serviceName(), properties.includeHeaders());

        var registration = new FilterRegistrationBean<>(filter);
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 10);
        registration.addUrlPatterns("/*");
        registration.setName("auditFilter");
        return registration;
    }
}
