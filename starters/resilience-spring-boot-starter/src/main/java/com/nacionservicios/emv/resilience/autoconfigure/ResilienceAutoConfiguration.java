package com.nacionservicios.emv.resilience.autoconfigure;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * Habilita los patrones de resiliencia con Resilience4j (circuit breaker, retry, bulkhead).
 *
 * <p>No define beans propios: Resilience4j trae su autoconfiguration en {@code resilience4j-spring-boot4} y este
 * starter aporta lo que hace falta para que funcione (AOP de AspectJ) y la bandera {@code app.infra.resilience.enabled}.
 * La receta de uso es anotar el adaptador de salida con {@code @CircuitBreaker} y {@code @Retry} y configurar la
 * instancia en {@code resilience4j.*}; ver {@code ResilienceBehaviourTest}. Dos detalles que conviene fijar siempre:
 * reintentar solo operaciones idempotentes (GET) y excluir {@code CallNotPermittedException} del retry, o el
 * reintento insiste contra un circuito ya abierto.
 *
 * <p>Inerte si {@code resilience4j} no está en el classpath.
 */
@AutoConfiguration
@EnableConfigurationProperties(ResiliencePlatformProperties.class)
@ConditionalOnClass(CircuitBreaker.class)
@ConditionalOnProperty(prefix = "app.infra.resilience", name = "enabled", matchIfMissing = true)
public class ResilienceAutoConfiguration {
}
