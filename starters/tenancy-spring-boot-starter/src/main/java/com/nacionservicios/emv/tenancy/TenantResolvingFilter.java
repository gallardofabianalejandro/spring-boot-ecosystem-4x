package com.nacionservicios.emv.tenancy;

import com.nacionservicios.emv.core.AppConstants;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;

import java.io.IOException;

/**
 * Resolves the tenant identifier from an HTTP header and makes it available
 * via {@link TenantContext}. Also writes the tenant ID to MDC for logging.
 * Restores MDC to its previous state after processing.
 */
public class TenantResolvingFilter extends HttpFilter {

    private final String headerName;
    private final boolean required;

    /**
     * Construct a TenantResolvingFilter with custom header name and requirement setting.
     */
    public TenantResolvingFilter(String headerName, boolean required) {
        this.headerName = headerName;
        this.required = required;
    }

    @Override
    protected void doFilter(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        var previousMdcContext = MDC.getCopyOfContextMap();
        try {
            String tenantId = resolveTenantId(request, response);
            if (tenantId != null) {
                TenantContext.set(tenantId);
                MDC.put(AppConstants.Mdc.TENANT_ID, tenantId);
            }
            chain.doFilter(request, response);
        } finally {
            TenantContext.clear();
            if (previousMdcContext != null) {
                MDC.setContextMap(previousMdcContext);
            } else {
                MDC.clear();
            }
        }
    }

    private String resolveTenantId(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String tenantId = request.getHeader(headerName);
        if (tenantId == null || tenantId.isBlank()) {
            if (required) {
                response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                response.getWriter().write("{\"error\":\"Missing required header: " + headerName + "\"}");
                return null;
            }
            return null;
        }
        return tenantId;
    }
}
