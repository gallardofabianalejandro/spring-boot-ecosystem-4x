package com.nacionservicios.emv.httpclient.interceptor;

import com.nacionservicios.emv.core.AppConstants;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

import java.io.IOException;

/**
 * Interceptor de RestClient que propaga el correlation-id como header
 * X-Request-ID en requests HTTP salientes.
 *
 * <p>Lee el correlation-id del MDC (puesto por MdcCorrelationIdFilter del
 * core starter) y lo agrega como header saliente. Si no está en el MDC,
 * no agrega el header.
 */
public class CorrelationIdPropagatingInterceptor implements ClientHttpRequestInterceptor {

    private static final Logger LOG = LoggerFactory.getLogger(CorrelationIdPropagatingInterceptor.class);

    @Override
    public ClientHttpResponse intercept(org.springframework.http.HttpRequest request,
                                       byte[] body,
                                       org.springframework.http.client.ClientHttpRequestExecution execution)
            throws IOException {
        String correlationId = MDC.get(AppConstants.Mdc.CORRELATION_ID);
        if (correlationId != null && !correlationId.isBlank()) {
            request.getHeaders().set(AppConstants.CORRELATION_ID_HEADER, correlationId);
            LOG.debug("Propagated correlation-id header: {}", AppConstants.CORRELATION_ID_HEADER);
        }
        return execution.execute(request, body);
    }
}
