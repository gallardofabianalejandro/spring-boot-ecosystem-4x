package com.nacionservicios.emv.errorhandling.autoconfigure;

import com.nacionservicios.emv.errorhandling.domain.ValidationException;
import com.nacionservicios.emv.errorhandling.errors.CommonErrorCodes;
import com.nacionservicios.emv.errorhandling.handler.GlobalExceptionHandler;
import io.micrometer.tracing.Tracer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ErrorHandlingAutoConfigurationTest {

    private final WebApplicationContextRunner contextRunner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ErrorHandlingAutoConfiguration.class));

    @Test
    void whenWebApplication_thenRegistersGlobalExceptionHandler() {
        contextRunner.run(context -> assertThat(context).hasSingleBean(GlobalExceptionHandler.class));
    }

    @Test
    void whenSpringSecurityPresent_thenRegistersSecurityExceptionHandler() {
        contextRunner.run(context -> assertThat(context)
                .hasSingleBean(com.nacionservicios.emv.errorhandling.web.SecurityExceptionHandler.class));
    }

    @Test
    void whenSpringSecurityAbsent_thenNoSecurityExceptionHandler() {
        contextRunner
                .withClassLoader(new org.springframework.boot.test.context.FilteredClassLoader(
                        org.springframework.security.access.AccessDeniedException.class))
                .run(context -> assertThat(context)
                        .doesNotHaveBean(com.nacionservicios.emv.errorhandling.web.SecurityExceptionHandler.class));
    }

    @Test
    void whenDisabledByProperty_thenNoBean() {
        contextRunner
                .withPropertyValues("app.infra.errors.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(GlobalExceptionHandler.class));
    }

    @Test
    void whenUserBeanPresent_thenBacksOff() {
        contextRunner
                .withUserConfiguration(CustomHandlerConfig.class)
                .run(context -> assertThat(context.getBean(GlobalExceptionHandler.class))
                        .isInstanceOf(CustomHandlerConfig.MarkerGlobalExceptionHandler.class));
    }

    @Test
    void validationException_fromFieldErrors_redactsSensitiveFields() {
        var properties = new ErrorHandlingProperties(true, false, false, "ERROR",
                java.util.List.of("email"), true, "https://api.nacionservicios.com.ar/errors");
        assertThat(properties.isSensitiveField("customer.email")).isTrue();
        assertThat(properties.isSensitiveField("customer.name")).isFalse();
    }

    @Test
    void validationException_carriesFieldErrors() {
        ValidationException ex = ValidationException.builder()
                .errorCode(CommonErrorCodes.VALIDATION_ERROR)
                .fieldErrors(Map.of("email", "formato inválido"))
                .build();
        assertThat(ex.fieldErrors()).containsEntry("email", "formato inválido");
        assertThat(ex.errorCode()).isEqualTo(CommonErrorCodes.VALIDATION_ERROR);
    }

    @Configuration
    static class CustomHandlerConfig {

        @Bean
        GlobalExceptionHandler globalExceptionHandler(ErrorHandlingProperties properties,
                                                        ObjectProvider<Tracer> tracerProvider) {
            return new MarkerGlobalExceptionHandler(properties, tracerProvider);
        }

        /** Solo para distinguir en el test que ganó el bean del usuario, no el default. */
        static class MarkerGlobalExceptionHandler extends GlobalExceptionHandler {
            MarkerGlobalExceptionHandler(ErrorHandlingProperties properties, ObjectProvider<Tracer> tracerProvider) {
                super(properties, tracerProvider);
            }
        }
    }
}
