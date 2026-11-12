package com.nacionservicios.emv.ai.gateway;

import org.springframework.web.client.RestClientResponseException;

/** Solo se reintenta ante 429 y 5xx; un 4xx del proveedor (key invalida, prompt malo) nunca mejora al reintentar. */
final class AiRetryPolicy {

    private AiRetryPolicy() {}

    static boolean isRetryable(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (t instanceof RestClientResponseException http) {
                int status = http.getStatusCode().value();
                return status == 429 || status >= 500;
            }
        }
        return false;
    }
}
