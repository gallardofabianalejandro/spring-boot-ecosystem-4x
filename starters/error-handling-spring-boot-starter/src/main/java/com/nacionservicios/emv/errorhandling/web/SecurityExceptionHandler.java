package com.nacionservicios.emv.errorhandling.web;

import com.nacionservicios.emv.errorhandling.errors.CommonErrorCodes;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Errores de seguridad lanzados dentro del controller (por ejemplo por `@PreAuthorize`): sin este handler caen en el
 * catch-all y se responden como 500. Solo se registra si Spring Security esta en el classpath.
 */
@RestControllerAdvice
@Order(Ordered.LOWEST_PRECEDENCE - 100)
public class SecurityExceptionHandler {

    private final ProblemFactory problems;

    public SecurityExceptionHandler(ProblemFactory problems) {
        this.problems = problems;
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ProblemDetail> handleAccessDenied(AccessDeniedException ex) {
        var code = CommonErrorCodes.FORBIDDEN;
        return problems.problem(HttpStatus.FORBIDDEN, code.code(), code.defaultMessage());
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ProblemDetail> handleAuthentication(AuthenticationException ex) {
        var code = CommonErrorCodes.UNAUTHORIZED;
        return problems.problem(HttpStatus.UNAUTHORIZED, code.code(), code.defaultMessage());
    }
}
