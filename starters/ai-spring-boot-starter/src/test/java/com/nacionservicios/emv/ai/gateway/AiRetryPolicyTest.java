package com.nacionservicios.emv.ai.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;

class AiRetryPolicyTest {

    private static HttpClientErrorException client(HttpStatus status) {
        return HttpClientErrorException.create(
                status, status.name(), HttpHeaders.EMPTY, new byte[0], StandardCharsets.UTF_8);
    }

    @Test
    void isRetryable_when429_thenTrue() {
        assertThat(AiRetryPolicy.isRetryable(client(HttpStatus.TOO_MANY_REQUESTS))).isTrue();
    }

    @Test
    void isRetryable_when5xx_thenTrue() {
        var ex = HttpServerErrorException.create(
                HttpStatus.BAD_GATEWAY, "bad", HttpHeaders.EMPTY, new byte[0], StandardCharsets.UTF_8);
        assertThat(AiRetryPolicy.isRetryable(ex)).isTrue();
    }

    @Test
    void isRetryable_when4xxOtherThan429_thenFalse() {
        assertThat(AiRetryPolicy.isRetryable(client(HttpStatus.BAD_REQUEST))).isFalse();
        assertThat(AiRetryPolicy.isRetryable(client(HttpStatus.UNAUTHORIZED))).isFalse();
    }

    @Test
    void isRetryable_whenStatusWrappedInCause_thenUnwrapped() {
        var wrapped = new RuntimeException("wrapper", client(HttpStatus.TOO_MANY_REQUESTS));
        assertThat(AiRetryPolicy.isRetryable(wrapped)).isTrue();
    }

    @Test
    void isRetryable_whenNoHttpStatus_thenFalse() {
        assertThat(AiRetryPolicy.isRetryable(new IllegalStateException("x"))).isFalse();
    }
}
