package com.nacionservicios.emv.httpaudit.core;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.FilterConfig;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;

/**
 * Filtro que audita requests HTTP con logging estructurado y contexto MDC.
 * Port de {@code RequestAuditFilter} 3.x -- fix: el template de log era un
 * text block con un {@code \n} final que ensuciaba la salida, ahora es un
 * literal simple de una linea.
 */
public class RequestAuditFilter implements Filter {

    private static final Logger log = LoggerFactory.getLogger(RequestAuditFilter.class);
    private static final String AUDIT_LOG_TEMPLATE =
            "AUDIT | Service: {} | Path: {} | Method: {} | Time: {}ms | User-Agent: {}";

    private final AuditConfiguration config;

    public record AuditConfiguration(String serviceName, boolean includeHeaders) {
        public AuditConfiguration {
            if (serviceName == null || serviceName.isBlank()) {
                serviceName = "unknown";
            }
        }
    }

    record RequestContext(String path, String method, String userAgent) {
        static RequestContext from(HttpServletRequest request, boolean includeHeaders) {
            return new RequestContext(
                    request.getRequestURI(),
                    request.getMethod(),
                    includeHeaders ? request.getHeader("User-Agent") : "N/A"
            );
        }
    }

    static final class AuditTiming {
        private final Instant start;

        private AuditTiming(Instant start) {
            this.start = start;
        }

        static AuditTiming start() {
            return new AuditTiming(Instant.now());
        }

        Duration complete() {
            return Duration.between(start, Instant.now());
        }
    }

    public RequestAuditFilter(String serviceName, boolean includeHeaders) {
        this.config = new AuditConfiguration(serviceName, includeHeaders);
    }

    public RequestAuditFilter(AuditConfiguration config) {
        this.config = config;
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        var httpRequest = (HttpServletRequest) request;
        var context = RequestContext.from(httpRequest, config.includeHeaders());
        var timing = AuditTiming.start();

        setMdcContext(context);
        try {
            chain.doFilter(request, response);
        } finally {
            logAuditInfo(context, timing.complete());
            MDC.clear();
        }
    }

    private void setMdcContext(RequestContext context) {
        MDC.put("service", config.serviceName());
        MDC.put("path", context.path());
        MDC.put("method", context.method());
    }

    private void logAuditInfo(RequestContext context, Duration duration) {
        log.info(AUDIT_LOG_TEMPLATE,
                config.serviceName(),
                context.path(),
                context.method(),
                duration.toMillis(),
                context.userAgent());
    }

    @Override
    public void init(FilterConfig filterConfig) {
    }

    @Override
    public void destroy() {
    }
}
