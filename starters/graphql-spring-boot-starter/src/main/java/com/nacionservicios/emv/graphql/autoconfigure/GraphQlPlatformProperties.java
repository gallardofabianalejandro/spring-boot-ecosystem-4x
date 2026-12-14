package com.nacionservicios.emv.graphql.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuracion transversal de GraphQL.
 *
 * <p>Prefijo: {@code app.infra.graphql}
 */
@ConfigurationProperties(prefix = "app.infra.graphql")
public record GraphQlPlatformProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("10") int maxDepth,
        @DefaultValue("200") int maxComplexity,
        @DefaultValue("false") boolean introspectionInProduction
) {
}
