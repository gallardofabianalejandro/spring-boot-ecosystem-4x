package com.nacionservicios.emv.grpc.security;

import com.nacionservicios.emv.grpc.context.GrpcCallerContext;
import io.grpc.Context;
import io.grpc.Contexts;
import io.grpc.Metadata;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import io.grpc.Status;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Valida el Bearer de la metadata {@code authorization} con el mismo JwtDecoder que usa REST. */
public class JwtServerInterceptor implements ServerInterceptor {

    private static final Logger LOG = LoggerFactory.getLogger(JwtServerInterceptor.class);
    private static final Metadata.Key<String> AUTHORIZATION =
            Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER);
    private static final String BEARER = "bearer ";
    private static final String SCOPE_PREFIX = "SCOPE_";

    private final JwtDecoder decoder;
    private final List<String> publicMethods;
    private final Map<String, List<String>> requiredScopes;
    private final JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();

    public JwtServerInterceptor(JwtDecoder decoder, List<String> publicMethods,
                                Map<String, List<String>> requiredScopes) {
        this.decoder = decoder;
        this.publicMethods = publicMethods;
        this.requiredScopes = requiredScopes;
    }

    @Override
    public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(
            ServerCall<ReqT, RespT> call, Metadata headers, ServerCallHandler<ReqT, RespT> next) {
        String method = call.getMethodDescriptor().getFullMethodName();
        if (isPublic(method)) {
            return next.startCall(call, headers);
        }
        String token = bearer(headers.get(AUTHORIZATION));
        if (token == null) {
            return reject(call, Status.UNAUTHENTICATED.withDescription("Missing bearer token"));
        }
        Jwt jwt;
        try {
            jwt = decoder.decode(token);
        } catch (BadJwtException e) {
            return reject(call, Status.UNAUTHENTICATED.withDescription("Invalid or expired token"));
        } catch (JwtException e) {
            LOG.warn("JWT decoder unavailable: {}", e.getClass().getSimpleName());
            return reject(call, Status.UNAVAILABLE.withDescription("Token validation unavailable"));
        }
        Collection<GrantedAuthority> granted = authorities.convert(jwt);
        Set<String> scopes = granted.stream().map(GrantedAuthority::getAuthority)
                .filter(a -> a.startsWith(SCOPE_PREFIX)).map(a -> a.substring(SCOPE_PREFIX.length()))
                .collect(Collectors.toUnmodifiableSet());
        if (!scopes.containsAll(required(method))) {
            return reject(call, Status.PERMISSION_DENIED.withDescription("Insufficient scope"));
        }
        var caller = new GrpcCallerContext.Caller(jwt.getSubject(), jwt.getClaims(), scopes, token);
        Context context = Context.current()
                .withValue(GrpcCallerContext.CALLER, caller)
                .withValue(GrpcAuthentication.KEY, new JwtAuthenticationToken(jwt, granted));
        return Contexts.interceptCall(context, call, headers, next);
    }

    private List<String> required(String fullMethod) {
        List<String> byMethod = requiredScopes.get(fullMethod);
        if (byMethod != null) {
            return byMethod;
        }
        String service = fullMethod.substring(0, Math.max(fullMethod.indexOf('/'), 0));
        return requiredScopes.getOrDefault(service, List.of());
    }

    private boolean isPublic(String fullMethod) {
        String service = fullMethod.substring(0, Math.max(fullMethod.indexOf('/'), 0));
        return publicMethods.stream().anyMatch(p -> p.equals("*") || p.equals(fullMethod)
                || (p.endsWith("/*") && p.substring(0, p.length() - 2).equals(service)));
    }

    private static String bearer(String header) {
        if (header == null || !header.toLowerCase(Locale.ROOT).startsWith(BEARER)) {
            return null;
        }
        String token = header.substring(BEARER.length()).trim();
        return token.isEmpty() ? null : token;
    }

    private static <ReqT, RespT> ServerCall.Listener<ReqT> reject(ServerCall<ReqT, RespT> call, Status status) {
        call.close(status, new Metadata());
        return new ServerCall.Listener<>() {
        };
    }
}
