package com.nacionservicios.emv.errorhandling.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.nacionservicios.emv.errorhandling.autoconfigure.ErrorHandlingProperties;
import com.nacionservicios.emv.errorhandling.errors.CommonErrorCodes;
import com.nacionservicios.emv.errorhandling.handler.GlobalExceptionHandler;
import com.nacionservicios.emv.errorhandling.web.ApiV1ExceptionHandler;
import com.nacionservicios.emv.errorhandling.web.ProblemFactory;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

class DependencyUnavailableExceptionTest {

    private static final ErrorHandlingProperties PROPERTIES =
            new ErrorHandlingProperties(true, false, false, "ERROR", List.of(), true, "https://api.example.com/errors");

    @Test
    void of_whenNamedDependency_thenDefaultCodeMessageAndCause() {
        var cause = new IOException("connect timed out");

        var ex = DependencyUnavailableException.of("basket-service", cause);

        assertThat(ex.errorCode()).isEqualTo(CommonErrorCodes.DEPENDENCY_UNAVAILABLE);
        assertThat(ex.errorCode().httpStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(ex.dependency()).isEqualTo("basket-service");
        assertThat(ex.getMessage()).contains("basket-service").doesNotContain("connect timed out");
        assertThat(ex.getCause()).isSameAs(cause);
    }

    @Test
    void of_whenCustomCode_thenKeepsIt() {
        var code = com.nacionservicios.emv.errorhandling.domain.ErrorCode.of("BASKET_UNAVAILABLE", "carrito caido", HttpStatus.SERVICE_UNAVAILABLE);

        assertThat(DependencyUnavailableException.of(code, "basket-service", null).errorCode().code()).isEqualTo("BASKET_UNAVAILABLE");
    }

    @Test
    void apiV1Handler_whenDependencyDown_then503WithRetryAfterAndCode() {
        var handler = new ApiV1ExceptionHandler(new ProblemFactory(PROPERTIES));

        var response = handler.dependencyUnavailable(DependencyUnavailableException.of("catalog-service", null));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo(ProblemFactory.RETRY_AFTER_SECONDS);
        assertThat(response.getBody().getProperties()).containsEntry("errorCode", "DEPENDENCY_UNAVAILABLE");
    }

    @Test
    void globalHandler_whenDependencyDown_then503WithRetryAfter() {
        var handler = new GlobalExceptionHandler(PROPERTIES, new DefaultListableBeanFactory().getBeanProvider(io.micrometer.tracing.Tracer.class));

        var response = handler.handleDependencyUnavailable(DependencyUnavailableException.of("catalog-service", null));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo(ProblemFactory.RETRY_AFTER_SECONDS);
        assertThat(response.getBody().getProperties()).containsEntry("errorCode", "DEPENDENCY_UNAVAILABLE");
    }
}
