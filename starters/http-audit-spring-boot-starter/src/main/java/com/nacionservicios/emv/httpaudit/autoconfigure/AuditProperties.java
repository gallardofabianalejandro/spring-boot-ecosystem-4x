package com.nacionservicios.emv.httpaudit.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Prefijo {@code app.infra.httpaudit} (el 3.x usaba {@code company.audit}).
 * Migrado del record 3.x -- que simulaba defaults con dos constructores extra
 * y factory methods -- a {@code @DefaultValue} del binder, la forma idiomatica.
 */
@ConfigurationProperties(prefix = "app.infra.httpaudit")
public record AuditProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("unknown") String serviceName,
        @DefaultValue("false") boolean includeHeaders
) {
}
