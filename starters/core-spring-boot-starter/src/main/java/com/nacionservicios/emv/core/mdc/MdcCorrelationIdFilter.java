package com.nacionservicios.emv.core.mdc;

import com.nacionservicios.emv.core.AppConstants;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;

/**
 * Consolida los dos MDCLoggingFilter idénticos de reconciliation_reporting_svc
 * y TheOneReconcilliator (mismo javadoc, mismo regex de sanitizado, mismo
 * header {@code X-Request-ID}).
 *
 * <p>A diferencia de ambos originales (que hacían {@code MDC.clear()} en el
 * finally), esta versión restaura el contexto previo de MDC — el patrón que
 * ya usaba bien {@code GlobalExceptionHandler} del starter de errores. Evita
 * perder claves de MDC puestas por un filtro anterior en la cadena.
 */
public class MdcCorrelationIdFilter extends HttpFilter {

    @Override
    protected void doFilter(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        Map<String, String> previousContext = MDC.getCopyOfContextMap();
        try {
            MDC.put(AppConstants.Mdc.CORRELATION_ID, resolveCorrelationId(request));
            MDC.put(AppConstants.Mdc.REQUEST_PATH, request.getRequestURI());
            MDC.put(AppConstants.Mdc.REQUEST_METHOD, request.getMethod());
            response.setHeader(AppConstants.CORRELATION_ID_HEADER, MDC.get(AppConstants.Mdc.CORRELATION_ID));
            chain.doFilter(request, response);
        } finally {
            if (previousContext != null) {
                MDC.setContextMap(previousContext);
            } else {
                MDC.clear();
            }
        }
    }

    private String resolveCorrelationId(HttpServletRequest request) {
        String incoming = request.getHeader(AppConstants.CORRELATION_ID_HEADER);
        if (incoming == null || incoming.isBlank()) {
            return UUID.randomUUID().toString();
        }
        return incoming.replaceAll(AppConstants.CORRELATION_ID_SANITIZE_REGEX, "");
    }
}
