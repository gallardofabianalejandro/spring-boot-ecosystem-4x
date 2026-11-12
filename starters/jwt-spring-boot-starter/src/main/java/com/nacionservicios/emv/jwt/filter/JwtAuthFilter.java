package com.nacionservicios.emv.jwt.filter;

import com.nacionservicios.emv.jwt.token.InvalidTokenException;
import com.nacionservicios.emv.jwt.token.JwtTokenService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Valida el access token del header {@code Authorization: Bearer} y deja la autenticación en el
 * {@code SecurityContext}. Un refresh token nunca sirve como access token. Mismo contrato de rutas
 * excluidas que el filtro api-key ({@code /**} prefijo, {@code /*} un nivel, resto exacto).
 */
public class JwtAuthFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthFilter.class);
    private static final String BEARER = "Bearer ";

    private final JwtTokenService tokens;
    private final List<String> excludedPaths;

    public JwtAuthFilter(JwtTokenService tokens, List<String> excludedPaths) {
        this.tokens = tokens;
        this.excludedPaths = excludedPaths != null ? excludedPaths : List.of();
    }

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        String path = request.getRequestURI();
        return excludedPaths.stream().anyMatch(pattern -> matches(path, pattern));
    }

    private static boolean matches(String path, String pattern) {
        if (pattern.endsWith("/**")) {
            return path.startsWith(pattern.substring(0, pattern.length() - 3));
        }
        if (pattern.endsWith("/*")) {
            String prefix = pattern.substring(0, pattern.length() - 2);
            return path.startsWith(prefix) && !path.substring(prefix.length()).contains("/");
        }
        return path.equals(pattern);
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith(BEARER)) {
            reject(response, "Missing bearer token");
            return;
        }
        try {
            var claims = tokens.parseAccess(header.substring(BEARER.length()).trim());
            var authorities = claims.roles().stream()
                    .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                    .toList();
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(claims.subject(), null, authorities));
        } catch (InvalidTokenException e) {
            log.warn("Rejected token for {}: {}", request.getRequestURI(), e.getMessage());
            reject(response, "Invalid token");
            return;
        }
        chain.doFilter(request, response);
    }

    private static void reject(HttpServletResponse response, String reason) throws IOException {
        SecurityContextHolder.clearContext();
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json");
        response.getWriter().write("{\"error\":\"" + reason + "\",\"status\":401}");
    }
}
