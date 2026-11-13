package com.nacionservicios.emv.errorhandling.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import com.nacionservicios.emv.errorhandling.domain.BadRequestException;
import com.nacionservicios.emv.errorhandling.errors.CommonErrorCodes;
import com.nacionservicios.emv.errorhandling.handler.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

class BadRequestHandlingTest {

    private final ErrorHandlingProperties properties = new ErrorHandlingProperties(
            true, false, false, "ERROR", java.util.List.of(), true, "https://api.example.com/errors");

    private final ObjectProvider<io.micrometer.tracing.Tracer> noTracer =
            new org.springframework.beans.factory.support.StaticListableBeanFactory()
                    .getBeanProvider(io.micrometer.tracing.Tracer.class);

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler(properties, noTracer);

    @Test
    void badRequestException_whenThrown_thenReturns400WithCode() {
        var response = handler.handleDomainException(BadRequestException.of("page debe ser >= 0"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().getDetail()).isEqualTo("page debe ser >= 0");
        assertThat(response.getBody().getProperties()).containsEntry("errorCode", CommonErrorCodes.BAD_REQUEST.code());
    }

    @Test
    void unreadableBody_whenMalformedJson_thenReturns400WithoutLeakingParserDetails() {
        var ex = new HttpMessageNotReadableException("JSON parse error: secret internals", (HttpInputMessage) null);

        var response = handler.handleUnreadableBody(ex);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().getDetail()).doesNotContain("secret internals");
    }

    @Test
    void missingParameter_whenRequiredParamAbsent_thenReturns400NamingIt() {
        var response = handler.handleMissingParameter(new MissingServletRequestParameterException("page", "int"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().getDetail()).contains("page");
    }

    @Test
    void typeMismatch_whenParamHasWrongType_thenReturns400NamingIt() {
        var ex = new MethodArgumentTypeMismatchException("abc", Integer.class, "size", null, new NumberFormatException());

        var response = handler.handleTypeMismatch(ex);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().getDetail()).contains("size");
    }
}
