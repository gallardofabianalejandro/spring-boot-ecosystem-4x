package com.nacionservicios.emv.errorhandling.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nacionservicios.emv.errorhandling.handler.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

class SpringWebErrorsTest {

    private final ErrorHandlingProperties properties = new ErrorHandlingProperties(
            true, false, false, "ERROR", java.util.List.of(), true, "https://api.example.com/errors");

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler(
            properties, new StaticListableBeanFactory().getBeanProvider(io.micrometer.tracing.Tracer.class));

    private static MockHttpServletRequest requestAccepting(String accept) {
        var request = new MockHttpServletRequest();
        request.addHeader("Accept", accept);
        return request;
    }

    @Test
    void generic_whenNoResourceFound_thenReturns404NotServerError() throws Exception {
        var ex = new NoResourceFoundException(HttpMethod.GET, "/webjars/x.js", "webjars/x.js");

        var response = handler.handleGenericException(ex, requestAccepting("application/json"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody().getProperties()).containsEntry("errorCode", "RESOURCE_NOT_FOUND");
    }

    @Test
    void generic_whenMethodNotSupported_thenReturns405() throws Exception {
        var ex = new HttpRequestMethodNotSupportedException("DELETE");

        var response = handler.handleGenericException(ex, requestAccepting("application/json"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);
    }

    @Test
    void generic_whenUnexpectedExceptionForApiClient_thenReturns500WithoutDetails() throws Exception {
        var response = handler.handleGenericException(new IllegalStateException("secret"), requestAccepting("application/json"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody().getDetail()).doesNotContain("secret");
    }

    @Test
    void generic_whenBrowserAsksForHtml_thenRethrowsSoTheErrorPageIsShown() {
        var ex = new NoResourceFoundException(HttpMethod.GET, "/x", "x");

        assertThatThrownBy(() -> handler.handleGenericException(ex, requestAccepting("text/html,application/xhtml+xml,*/*;q=0.8")))
                .isSameAs(ex);
    }

    @Test
    void generic_whenAcceptIsMissing_thenAnswersJson() throws Exception {
        var response = handler.handleGenericException(new IllegalStateException("x"), new MockHttpServletRequest());

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
    }

    @Test
    void idempotency_whenKeyReusedWithOtherBody_thenReturns422() {
        var response = handler.handleIdempotencyConflict(new com.nacionservicios.emv.core.idempotency.IdempotencyConflictException("k"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(response.getBody().getProperties()).containsEntry("errorCode", "IDEMPOTENCY_KEY_REUSED");
    }

    @Test
    void idempotency_whenRequestInProgress_thenReturns409WithRetryAfter() {
        var response = handler.handleRequestInProgress(new com.nacionservicios.emv.core.idempotency.RequestInProgressException("k"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getHeaders().getFirst("Retry-After")).isNotBlank();
        assertThat(response.getBody().getProperties()).containsEntry("errorCode", "REQUEST_IN_PROGRESS");
    }

    @Test
    void idempotency_whenKeyHeaderMissing_thenReturns400() {
        var response = handler.handleMissingIdempotencyKey(new com.nacionservicios.emv.core.idempotency.MissingIdempotencyKeyException("Idempotency-Key"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().getProperties()).containsEntry("errorCode", "IDEMPOTENCY_KEY_MISSING");
    }
}
