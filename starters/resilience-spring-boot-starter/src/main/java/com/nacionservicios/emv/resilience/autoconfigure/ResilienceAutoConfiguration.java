package com.nacionservicios.emv.resilience.autoconfigure;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * Autoconfiguration para patrones de resiliencia usando Resilience4j.
 *
 * <p>El starter es inerte si {@code resilience4j-core} no está en el classpath
 * (condicional {@code @ConditionalOnClass(CircuitBreaker.class)}). Resilience4j
 * trae su propia autoconfiguration en {@code resilience4j-spring-boot4}, que se
 * activa cuando este bean esté presente.
 *
 * <p>Nota: Spring Framework 7 (que trae el BOM de Boot 4.1) incluye soporte
 * nativo para @Retry declarativo. Ver {@link org.springframework.retry.annotation.Retry}
 * en {@code spring-retry} (opcional).
 */
@AutoConfiguration
@EnableConfigurationProperties(ResiliencePlatformProperties.class)
@ConditionalOnClass(CircuitBreaker.class)
@ConditionalOnProperty(prefix = "app.infra.resilience", name = "enabled", matchIfMissing = true)
public class ResilienceAutoConfiguration {
    // Resilience4j 2.4.0 provide their own autoconfiguration beans.
    // This class acts as a guard to ensure the starter is only active
    // when resilience4j is in the classpath and enabled.
}
