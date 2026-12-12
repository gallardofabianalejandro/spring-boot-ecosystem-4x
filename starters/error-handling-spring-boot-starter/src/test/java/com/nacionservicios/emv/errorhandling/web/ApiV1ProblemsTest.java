package com.nacionservicios.emv.errorhandling.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.nacionservicios.emv.errorhandling.autoconfigure.ErrorHandlingProperties;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.MissingRequestHeaderException;

class ApiV1ProblemsTest {

    private static ErrorHandlingProperties properties(boolean exposeCodes) {
        return new ErrorHandlingProperties(true, false, false, "ERROR", List.of(), exposeCodes, "https://api.example.com/errors");
    }

    private final ProblemFactory problems = new ProblemFactory(properties(true));
    private final ApiV1ExceptionHandler handler = new ApiV1ExceptionHandler(problems);

    @Test
    void problem_whenCodesAreExposed_thenHasErrorCodeTypeAndTimestamp() {
        var response = problems.problem(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "no existe");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
        var body = response.getBody();
        assertThat(body.getDetail()).isEqualTo("no existe");
        assertThat(body.getProperties()).containsEntry("errorCode", "ORDER_NOT_FOUND").containsKey("timestamp");
        assertThat(body.getType().toString()).startsWith("https://api.example.com/errors");
    }

    @Test
    void problem_whenCodesAreHidden_thenNoErrorCode() {
        var response = new ProblemFactory(properties(false)).problem(HttpStatus.BAD_REQUEST, "X", "d");

        assertThat(response.getBody().getProperties()).doesNotContainKey("errorCode");
    }

    @Test
    void withRetryAfter_whenGivenAProblem_thenKeepsBodyAndAddsTheHeader() {
        var response = problems.withRetryAfter(problems.problem(HttpStatus.SERVICE_UNAVAILABLE, "DEP_DOWN", "caida"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("5");
        assertThat(response.getBody().getProperties()).containsEntry("errorCode", "DEP_DOWN");
    }

    @Test
    void illegalArgument_whenDomainRuleFails_then422ValidationError() {
        var response = handler.domainValidation(new IllegalArgumentException("largo maximo 100"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(response.getBody().getProperties()).containsEntry("errorCode", "VALIDATION_ERROR");
    }

    @Test
    void missingHeader_whenAbsent_then400NamingIt() throws Exception {
        var parameter = new MethodParameter(ApiV1ProblemsTest.class.getDeclaredMethod("sample", String.class), 0);

        var response = handler.missingHeader(new MissingRequestHeaderException("Idempotency-Key", parameter));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().getDetail()).contains("Idempotency-Key");
    }

    @SuppressWarnings("unused")
    private static void sample(String header) {}
}
