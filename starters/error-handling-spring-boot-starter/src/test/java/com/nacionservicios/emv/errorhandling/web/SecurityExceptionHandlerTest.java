package com.nacionservicios.emv.errorhandling.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.nacionservicios.emv.errorhandling.autoconfigure.ErrorHandlingProperties;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;

class SecurityExceptionHandlerTest {

    private final SecurityExceptionHandler handler = new SecurityExceptionHandler(new ProblemFactory(
            new ErrorHandlingProperties(true, false, false, "ERROR", java.util.List.of(), true, "https://api.example.com/errors")));

    @Test
    void accessDenied_whenRoleIsMissing_thenReturns403WithForbiddenCode() {
        var response = handler.handleAccessDenied(new AccessDeniedException("Access Denied"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody().getProperties()).containsEntry("errorCode", "FORBIDDEN");
        assertThat(response.getBody().getDetail()).doesNotContain("Access Denied");
    }

    @Test
    void authentication_whenNoCredentials_thenReturns401WithUnauthorizedCode() {
        var response = handler.handleAuthentication(new AuthenticationCredentialsNotFoundException("sin credenciales"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody().getProperties()).containsEntry("errorCode", "UNAUTHORIZED");
    }
}
