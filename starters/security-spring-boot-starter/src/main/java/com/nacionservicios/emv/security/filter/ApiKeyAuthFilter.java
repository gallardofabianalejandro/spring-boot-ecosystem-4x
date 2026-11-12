package com.nacionservicios.emv.security.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;
import java.util.List;

/**
 * Filtro de autenticación por API-Key. Valida el header (por defecto X-API-Key)
 * contra el valor configurado, permitiendo rutas excluidas (swagger, actuator, etc).
 * Consolidación de ApiKeyRequestFilter de reconciliation_reporting_svc y TheOneReconcilliator.
 */
@Slf4j
public class ApiKeyAuthFilter extends OncePerRequestFilter {

    private final String headerName;
    private final String validApiKey;
    private final List<String> excludedPaths;

    public ApiKeyAuthFilter(String headerName, String validApiKey, List<String> excludedPaths) {
        this.headerName = headerName != null ? headerName : "X-API-Key";
        this.validApiKey = validApiKey;
        this.excludedPaths = excludedPaths == null ? Collections.emptyList()
                : excludedPaths.stream().map(ApiKeyAuthFilter::withLeadingSlash).toList();
    }

    /** getRequestURI() siempre empieza con "/": un patron sin barra inicial nunca podria coincidir. */
    private static String withLeadingSlash(String pattern) {
        return pattern.startsWith("/") ? pattern : "/" + pattern;
    }

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        String requestPath = request.getRequestURI();
        return excludedPaths.stream().anyMatch(pattern -> matchesPattern(requestPath, pattern));
    }

    private boolean matchesPattern(String requestPath, String pattern) {
        if (pattern.endsWith("/**")) {
            String prefix = pattern.substring(0, pattern.length() - 3);
            return requestPath.startsWith(prefix);
        } else if (pattern.endsWith("/*")) {
            String prefix = pattern.substring(0, pattern.length() - 2);
            return requestPath.startsWith(prefix) && !requestPath.substring(prefix.length()).contains("/");
        } else {
            return requestPath.equals(pattern);
        }
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {
        log.debug("ApiKeyAuthFilter processing request for: {}", request.getRequestURI());

        String requestApiKey = request.getHeader(headerName);

        if (validApiKey != null && validApiKey.equals(requestApiKey)) {
            log.debug("Valid API Key found for: {}", request.getRequestURI());
            UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                    "api-key-user", null,
                    Collections.singletonList(new SimpleGrantedAuthority("ROLE_API_USER")));
            SecurityContextHolder.getContext().setAuthentication(authentication);
            filterChain.doFilter(request, response);
        } else {
            log.warn("Invalid or missing API Key for URI: {}", request.getRequestURI());
            SecurityContextHolder.clearContext();
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            response.getWriter().write("{\"error\":\"Invalid or missing API Key\",\"status\":401}");
        }
    }
}
