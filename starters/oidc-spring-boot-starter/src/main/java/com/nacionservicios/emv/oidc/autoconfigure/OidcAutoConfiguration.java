package com.nacionservicios.emv.oidc.autoconfigure;

import com.nacionservicios.emv.oidc.converter.ClaimRolesConverter;
import com.nacionservicios.emv.oidc.converter.OidcJwtAuthenticationConverter;
import com.nacionservicios.emv.security.autoconfigure.ConditionalOnSecurityMode;
import com.nacionservicios.emv.security.autoconfigure.SecurityAutoConfiguration;
import com.nacionservicios.emv.security.autoconfigure.SecurityProperties;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.ArrayList;
import java.util.List;

/**
 * Registra los conversores de roles solo con {@code app.infra.security.mode=oidc}. La cadena de seguridad y el
 * {@code issuer-uri} los define el servicio (propiedades estandar de Spring Boot).
 */
@AutoConfiguration(after = SecurityAutoConfiguration.class)
@EnableConfigurationProperties(OidcProperties.class)
@ConditionalOnClass(JwtAuthenticationToken.class)
@ConditionalOnProperty(prefix = "app.infra.oidc", name = "enabled", matchIfMissing = true)
public class OidcAutoConfiguration {

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnSecurityMode(SecurityProperties.Mode.OIDC)
    static class OidcModeConfiguration {

        @Bean
        @ConditionalOnMissingBean(ClaimRolesConverter.class)
        ClaimRolesConverter claimRolesConverter(OidcProperties properties) {
            List<String> paths = new ArrayList<>(properties.rolesClaims());
            if (properties.clientId() != null && !properties.clientId().isBlank()) {
                paths.add("resource_access." + properties.clientId() + ".roles");
            }
            return new ClaimRolesConverter(paths, properties.authorityPrefix());
        }

        @Bean
        @ConditionalOnMissingBean(OidcJwtAuthenticationConverter.class)
        OidcJwtAuthenticationConverter oidcJwtAuthenticationConverter(ClaimRolesConverter roles, OidcProperties properties) {
            return new OidcJwtAuthenticationConverter(roles, properties.principalClaim());
        }
    }
}
