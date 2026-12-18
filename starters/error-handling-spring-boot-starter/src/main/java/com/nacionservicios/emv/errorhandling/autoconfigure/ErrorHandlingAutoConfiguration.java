package com.nacionservicios.emv.errorhandling.autoconfigure;

import com.nacionservicios.emv.errorhandling.handler.GlobalExceptionHandler;
import com.nacionservicios.emv.errorhandling.web.ApiV1ExceptionHandler;
import com.nacionservicios.emv.errorhandling.web.ProblemFactory;
import io.micrometer.tracing.Tracer;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Fixes respecto del starter 3.x: {@code spring-web} y {@code micrometer-tracing}
 * ya no son dependencias compile obligatorias (pasaron a {@code optional} en
 * el pom) — acá se vuelven condición explícita en vez de arrastrarse siempre
 * a cualquier consumidor. Se agregó {@code @ConditionalOnWebApplication}
 * (antes se activaba siempre) y se eliminó la {@code @Configuration} vacía
 * sin referenciar del original.
 */
@AutoConfiguration
@EnableConfigurationProperties(ErrorHandlingProperties.class)
@ConditionalOnWebApplication
@ConditionalOnClass(RestControllerAdvice.class)
@ConditionalOnProperty(prefix = "app.infra.errors", name = "enabled", matchIfMissing = true)
public class ErrorHandlingAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(GlobalExceptionHandler.class)
    public GlobalExceptionHandler globalExceptionHandler(ErrorHandlingProperties properties,
                                                           ObjectProvider<Tracer> tracerProvider) {
        return new GlobalExceptionHandler(properties, tracerProvider);
    }

    @Bean
    @ConditionalOnMissingBean(ProblemFactory.class)
    public ProblemFactory problemFactory(ErrorHandlingProperties properties) {
        return new ProblemFactory(properties);
    }

    /** Solo con Spring Security en el classpath: AccessDenied/Authentication dentro del controller responden 403/401. */
    @org.springframework.context.annotation.Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "org.springframework.security.access.AccessDeniedException")
    static class SecurityErrorsConfiguration {

        @Bean
        @ConditionalOnMissingBean(com.nacionservicios.emv.errorhandling.web.SecurityExceptionHandler.class)
        com.nacionservicios.emv.errorhandling.web.SecurityExceptionHandler securityExceptionHandler(ProblemFactory problems) {
            return new com.nacionservicios.emv.errorhandling.web.SecurityExceptionHandler(problems);
        }
    }

    @Bean
    @ConditionalOnMissingBean(ApiV1ExceptionHandler.class)
    public ApiV1ExceptionHandler apiV1ExceptionHandler(ProblemFactory problems) {
        return new ApiV1ExceptionHandler(problems);
    }
}
