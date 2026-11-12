package com.nacionservicios.emv.jwt.autoconfigure;

import com.nacionservicios.emv.jwt.filter.JwtAuthFilter;
import com.nacionservicios.emv.jwt.token.JwtTokenService;
import com.nacionservicios.emv.security.autoconfigure.ConditionalOnSecurityMode;
import com.nacionservicios.emv.security.autoconfigure.SecurityAutoConfiguration;
import com.nacionservicios.emv.security.autoconfigure.SecurityProperties;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import java.time.Clock;

/**
 * Registra el servicio de tokens y el filtro JWT solo con {@code app.infra.security.mode=jwt}.
 * Con cualquier otro modo no se crea ningún bean de este starter (un solo mecanismo activo por vez).
 */
@AutoConfiguration(after = SecurityAutoConfiguration.class)
@EnableConfigurationProperties(JwtProperties.class)
@ConditionalOnWebApplication
@ConditionalOnClass(NimbusJwtEncoder.class)
@ConditionalOnProperty(prefix = "app.infra.jwt", name = "enabled", matchIfMissing = true)
public class JwtAutoConfiguration {

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnSecurityMode(SecurityProperties.Mode.JWT)
    static class JwtModeConfiguration {

        @Bean
        @ConditionalOnMissingBean(JwtTokenService.class)
        JwtTokenService jwtTokenService(JwtProperties properties) {
            return new JwtTokenService(properties, Clock.systemUTC());
        }

        @Bean
        @ConditionalOnMissingBean(JwtAuthFilter.class)
        JwtAuthFilter jwtAuthFilter(JwtTokenService tokens, JwtProperties properties) {
            return new JwtAuthFilter(tokens, properties.excludedPaths());
        }
    }
}
