package com.nacionservicios.emv.security.autoconfigure;

import com.nacionservicios.emv.security.filter.ApiKeyAuthFilter;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import com.nacionservicios.emv.security.resource.ResourceJwtDecoders;
import com.nacionservicios.emv.security.resource.ResourceSecurityFilterChains;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Auto-configuración del starter de seguridad por API-Key.
 * Solo se activa si:
 * 1. Hay Spring Security en el classpath (ConditionalOnClass sobre SecurityFilterChain)
 * 2. Es una aplicación web (ConditionalOnWebApplication)
 * 3. La propiedad app.infra.security.enabled = true
 * 4. No hay un ApiKeyAuthFilter customizado (ConditionalOnMissingBean)
 * 5. app.infra.security.mode = api-key (default). Con mode=jwt el filtro api-key nunca se registra.
 *
 * Nota: El filtro se registra solo si apiKey.enabled=true y apiKey.value está configurado.
 */
@AutoConfiguration
@EnableConfigurationProperties(SecurityProperties.class)
@ConditionalOnWebApplication
@ConditionalOnClass(SecurityFilterChain.class)
@ConditionalOnProperty(prefix = "app.infra.security", name = "enabled", matchIfMissing = true)
public class SecurityAutoConfiguration {

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnSecurityMode(SecurityProperties.Mode.API_KEY)
    static class ApiKeyModeConfiguration {

        @Bean
        @ConditionalOnMissingBean(ApiKeyAuthFilter.class)
        @ConditionalOnProperty(prefix = "app.infra.security.api-key", name = "enabled", havingValue = "true")
        public ApiKeyAuthFilter apiKeyAuthFilter(SecurityProperties properties) {
            if (properties.apiKey() == null || properties.apiKey().value() == null) {
                throw new IllegalArgumentException(
                        "app.infra.security.api-key.value must be configured when api-key.enabled=true");
            }
            return new ApiKeyAuthFilter(
                    properties.apiKey().headerName(),
                    properties.apiKey().value(),
                    properties.apiKey().excludedPaths()
            );
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnSecurityMode(SecurityProperties.Mode.RESOURCE)
    @ConditionalOnClass(NimbusJwtDecoder.class)
    static class ResourceModeConfiguration {

        @Bean
        @ConditionalOnMissingBean(JwtDecoder.class)
        JwtDecoder resourceJwtDecoder(SecurityProperties properties) {
            return ResourceJwtDecoders.create(properties.resource());
        }

        @Bean
        @ConditionalOnMissingBean(SecurityFilterChain.class)
        SecurityFilterChain resourceSecurityFilterChain(HttpSecurity http, JwtDecoder decoder, SecurityProperties properties)
                throws Exception {
            return ResourceSecurityFilterChains.build(http, decoder, properties.resource());
        }
    }
}
