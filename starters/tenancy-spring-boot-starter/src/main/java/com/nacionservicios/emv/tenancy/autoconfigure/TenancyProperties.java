package com.nacionservicios.emv.tenancy.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Properties for multi-tenancy configuration, prefixed {@code app.infra.tenancy}.
 * Allows customization of the tenant header name and requirement setting.
 */
@ConfigurationProperties(prefix = "app.infra.tenancy")
public record TenancyProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("X-Tenant-Id") String headerName,
        @DefaultValue("false") boolean required
) {
}
