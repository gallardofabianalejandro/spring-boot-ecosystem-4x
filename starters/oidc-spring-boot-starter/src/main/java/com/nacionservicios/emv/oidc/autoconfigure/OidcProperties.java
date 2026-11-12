package com.nacionservicios.emv.oidc.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.util.List;

/**
 * Properties del starter OIDC, prefijo {@code app.infra.oidc}. Los defaults corresponden a Keycloak.
 * {@code clientId}: si se define, ademas de {@code rolesClaims} se leen los roles del cliente en
 * {@code resource_access.<clientId>.roles}.
 */
@ConfigurationProperties(prefix = "app.infra.oidc")
public record OidcProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("realm_access.roles") List<String> rolesClaims,
        String clientId,
        @DefaultValue("preferred_username") String principalClaim,
        @DefaultValue("ROLE_") String authorityPrefix
) {
}
