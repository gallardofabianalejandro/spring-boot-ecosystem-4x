package com.nacionservicios.emv.graphql.web;

import graphql.GraphQLContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.graphql.server.WebGraphQlInterceptor;
import org.springframework.graphql.server.WebGraphQlRequest;
import org.springframework.graphql.server.WebGraphQlResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.util.LinkedMultiValueMap;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CorrelationIdWebInterceptorTest {

    private final CorrelationIdWebInterceptor interceptor = new CorrelationIdWebInterceptor();
    private final AtomicReference<String> mdcDuringChain = new AtomicReference<>();
    private final AtomicReference<Object> contextDuringChain = new AtomicReference<>();
    private final HttpHeaders responseHeaders = new HttpHeaders();

    @AfterEach
    void cleanMdc() {
        MDC.clear();
    }

    @Test
    void intercept_whenHeaderPresent_thenSanitizedInContextMdcAndResponse() {
        var response = run(request("abc<script>-1"));

        assertThat(contextDuringChain.get()).isEqualTo("abcscript-1");
        assertThat(mdcDuringChain.get()).isEqualTo("abcscript-1");
        assertThat(response.getResponseHeaders().getFirst("X-Request-ID")).isEqualTo("abcscript-1");
    }

    @Test
    void intercept_whenHeaderMissing_thenGeneratesOne() {
        run(request(null));

        assertThat(contextDuringChain.get()).asString().isNotBlank();
        assertThat(responseHeaders.getFirst("X-Request-ID")).isEqualTo(contextDuringChain.get());
    }

    @Test
    void intercept_whenHeaderBlank_thenGeneratesOne() {
        run(request("  "));

        assertThat(contextDuringChain.get()).asString().isNotBlank();
    }

    @Test
    void intercept_whenDone_thenRestoresPreviousMdc() {
        MDC.put("correlationId", "previo");
        MDC.put("otra", "clave");

        run(request("nuevo"));

        assertThat(mdcDuringChain.get()).isEqualTo("nuevo");
        assertThat(MDC.get("correlationId")).isEqualTo("previo");
        assertThat(MDC.get("otra")).isEqualTo("clave");
    }

    @Test
    void intercept_whenNoPreviousMdc_thenClearsKey() {
        run(request("nuevo"));

        assertThat(MDC.get("correlationId")).isNull();
    }

    @Test
    void intercept_whenChainFails_thenStillRestoresMdc() {
        WebGraphQlInterceptor.Chain chain = req -> Mono.error(new IllegalStateException("x"));

        interceptor.intercept(request("nuevo"), chain).onErrorResume(e -> Mono.empty()).block();

        assertThat(MDC.get("correlationId")).isNull();
    }

    private WebGraphQlResponse run(WebGraphQlRequest request) {
        WebGraphQlResponse response = mock(WebGraphQlResponse.class);
        when(response.getResponseHeaders()).thenReturn(responseHeaders);
        WebGraphQlInterceptor.Chain chain = req -> {
            mdcDuringChain.set(MDC.get("correlationId"));
            GraphQLContext context = req.toExecutionInput().getGraphQLContext();
            contextDuringChain.set(context.get("correlationId"));
            return Mono.just(response);
        };
        return interceptor.intercept(request, chain).block();
    }

    private WebGraphQlRequest request(String correlationId) {
        var headers = new HttpHeaders();
        if (correlationId != null) {
            headers.add("X-Request-ID", correlationId);
        }
        return new WebGraphQlRequest(URI.create("http://localhost/graphql"), headers, new LinkedMultiValueMap<>(),
                null, Map.of(), Map.of("query", "{ ping }"), "1", Locale.ROOT);
    }
}
