package com.nacionservicios.emv.errorhandling.web;

import com.nacionservicios.emv.errorhandling.domain.DependencyUnavailableException;
import java.util.LinkedHashMap;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;

/** Errores comunes a los controllers marcados con {@link ApiV1}: header faltante, validacion y reglas de entrada del dominio. */
@RestControllerAdvice(annotations = ApiV1.class)
@Order(Ordered.LOWEST_PRECEDENCE)
public class ApiV1ExceptionHandler {

    private final ProblemFactory problems;

    public ApiV1ExceptionHandler(ProblemFactory problems) {
        this.problems = problems;
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    ResponseEntity<ProblemDetail> missingHeader(MissingRequestHeaderException e) {
        return problems.problem(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "Falta el header " + e.getHeaderName());
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    ResponseEntity<ProblemDetail> parameterValidation(HandlerMethodValidationException e) {
        var fieldErrors = new LinkedHashMap<String, String>();
        e.getParameterValidationResults().forEach(result -> result.getResolvableErrors().forEach(error -> {
            var name = result.getMethodParameter().getParameterName();
            fieldErrors.putIfAbsent(name == null ? "parametro" : name, String.valueOf(error.getDefaultMessage()));
        }));
        var response = problems.problem(HttpStatus.UNPROCESSABLE_CONTENT, "VALIDATION_ERROR", "Error de validación");
        var body = response.getBody();
        if (body != null) {
            body.setProperty("fieldErrors", fieldErrors);
        }
        return response;
    }

    /** Reglas de entrada del dominio (largos, formato) que no atrapo la validacion del request. */
    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ProblemDetail> domainValidation(IllegalArgumentException e) {
        return problems.problem(HttpStatus.UNPROCESSABLE_CONTENT, "VALIDATION_ERROR", e.getMessage());
    }

    /** Una dependencia (otro servicio) no respondio: 503 con Retry-After, sin detalle tecnico. */
    @ExceptionHandler(DependencyUnavailableException.class)
    public ResponseEntity<ProblemDetail> dependencyUnavailable(DependencyUnavailableException e) {
        return problems.withRetryAfter(problems.problem(HttpStatus.SERVICE_UNAVAILABLE, e.errorCode().code(), e.getMessage()));
    }
}
