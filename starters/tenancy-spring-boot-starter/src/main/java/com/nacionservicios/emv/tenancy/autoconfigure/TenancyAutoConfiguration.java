package com.nacionservicios.emv.tenancy.autoconfigure;

import com.nacionservicios.emv.tenancy.TenantResolvingFilter;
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
 * Auto-configuration for multi-tenancy support. Registers the
 * {@link TenantResolvingFilter} as a servlet filter that extracts the tenant ID
 * from an HTTP header and makes it available via {@code TenantContext}.
 * The filter order is set just after the MDC correlation ID filter.
 *
 * Note: Registered after {@link TenancyPropertiesAutoConfiguration} to ensure
 * properties are available before the filter is registered.
 */
@AutoConfiguration(after = TenancyPropertiesAutoConfiguration.class)
@ConditionalOnWebApplication
@ConditionalOnClass(Filter.class)
@ConditionalOnProperty(prefix = "app.infra.tenancy", name = "enabled", matchIfMissing = true)
public class TenancyAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(TenantResolvingFilter.class)
    public FilterRegistrationBean<TenantResolvingFilter> tenantResolvingFilterRegistration(
            TenancyProperties properties) {
        var filter = new TenantResolvingFilter(properties.headerName(), properties.required());
        var registration = new FilterRegistrationBean<>(filter);
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 1);
        registration.addUrlPatterns("/*");
        registration.setName("tenantResolvingFilter");
        return registration;
    }
}
