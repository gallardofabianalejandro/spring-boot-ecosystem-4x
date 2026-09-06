package com.nacionservicios.emv.tenancy.autoconfigure;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * Auto-configuration for tenancy properties. Registered separately from
 * {@link TenancyAutoConfiguration} to ensure TenancyProperties are available
 * even in non-web contexts, allowing the property binding to work correctly.
 */
@AutoConfiguration
@EnableConfigurationProperties(TenancyProperties.class)
@ConditionalOnProperty(prefix = "app.infra.tenancy", name = "enabled", matchIfMissing = true)
public class TenancyPropertiesAutoConfiguration {
}
