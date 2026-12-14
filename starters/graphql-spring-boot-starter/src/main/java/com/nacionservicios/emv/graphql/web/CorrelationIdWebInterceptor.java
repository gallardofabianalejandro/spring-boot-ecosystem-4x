package com.nacionservicios.emv.graphql.web;

import com.nacionservicios.emv.core.AppConstants;
import org.slf4j.MDC;
import org.springframework.graphql.server.WebGraphQlInterceptor;
import org.springframework.graphql.server.WebGraphQlRequest;
import org.springframework.graphql.server.WebGraphQlResponse;
import reactor.core.publisher.Mono;

import java.util.Map;
import java.util.UUID;

/**
 * Lee {@code X-Request-ID} (mismo saneado que el filtro HTTP del core), lo deja en el contexto
 * GraphQL y en el MDC durante la ejecucion, y lo devuelve en el header de respuesta.
 */
public class CorrelationIdWebInterceptor implements WebGraphQlInterceptor {

    @Override
    public Mono<WebGraphQlResponse> intercept(WebGraphQlRequest request, Chain chain) {
        String correlationId = resolve(request);
        request.configureExecutionInput((input, builder) ->
                builder.graphQLContext(Map.of(AppConstants.Mdc.CORRELATION_ID, correlationId)).build());
        return Mono.defer(() -> {
            Map<String, String> previous = MDC.getCopyOfContextMap();
            MDC.put(AppConstants.Mdc.CORRELATION_ID, correlationId);
            return chain.next(request).doFinally(signal -> restore(previous));
        }).map(response -> {
            response.getResponseHeaders().set(AppConstants.CORRELATION_ID_HEADER, correlationId);
            return response;
        });
    }

    private static String resolve(WebGraphQlRequest request) {
        String incoming = request.getHeaders().getFirst(AppConstants.CORRELATION_ID_HEADER);
        if (incoming == null || incoming.isBlank()) {
            return UUID.randomUUID().toString();
        }
        return incoming.replaceAll(AppConstants.CORRELATION_ID_SANITIZE_REGEX, "");
    }

    private static void restore(Map<String, String> previous) {
        if (previous != null) {
            MDC.setContextMap(previous);
        } else {
            MDC.clear();
        }
    }
}
