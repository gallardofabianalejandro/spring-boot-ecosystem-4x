package com.nacionservicios.emv.grpc.security;

import com.nacionservicios.emv.grpc.context.GrpcCallerContext;
import com.nacionservicios.emv.grpc.support.EchoService;
import com.nacionservicios.emv.grpc.support.InProcessHarness;
import com.nacionservicios.emv.grpc.support.Jwts;
import io.grpc.Metadata;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.MetadataUtils;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServerInterceptorTest {

    private static final Metadata.Key<String> AUTHORIZATION =
            Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER);

    private final AtomicReference<Authentication> seenAuthentication = new AtomicReference<>();

    private JwtServerInterceptor interceptor(List<String> publicMethods, Map<String, List<String>> scopes) {
        return new JwtServerInterceptor(Jwts.decoder(), publicMethods, scopes);
    }

    private String subjectOrNone(String ignored) {
        seenAuthentication.set(GrpcAuthentication.current().orElse(null));
        return GrpcCallerContext.subject().orElse("none");
    }

    private io.grpc.ClientInterceptor bearer(String token) {
        var md = new Metadata();
        md.put(AUTHORIZATION, "Bearer " + token);
        return MetadataUtils.newAttachHeadersInterceptor(md);
    }

    @Test
    void interceptCall_whenNoToken_thenUnauthenticated() {
        try (var h = InProcessHarness.start(this::subjectOrNone, interceptor(List.of(), Map.of()))) {
            assertThatThrownBy(() -> h.call("x"))
                    .isInstanceOfSatisfying(StatusRuntimeException.class,
                            e -> assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.UNAUTHENTICATED));
        }
    }

    @Test
    void interceptCall_whenTokenValid_thenPassesAndExposesSubjectAndAuthentication() {
        try (var h = InProcessHarness.start(this::subjectOrNone, interceptor(List.of(), Map.of()))) {
            String token = Jwts.token("user-42", "orders:read", Duration.ofMinutes(5));

            assertThat(h.call("x", bearer(token))).isEqualTo("user-42");
            assertThat(seenAuthentication.get()).isNotNull();
            assertThat(seenAuthentication.get().getName()).isEqualTo("user-42");
        }
    }

    @Test
    void interceptCall_whenTokenExpired_thenUnauthenticated() {
        try (var h = InProcessHarness.start(this::subjectOrNone, interceptor(List.of(), Map.of()))) {
            String token = Jwts.token("user-42", "orders:read", Duration.ofMinutes(-5));

            assertThatThrownBy(() -> h.call("x", bearer(token)))
                    .isInstanceOfSatisfying(StatusRuntimeException.class,
                            e -> assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.UNAUTHENTICATED));
        }
    }

    @Test
    void interceptCall_whenTokenMalformed_thenUnauthenticated() {
        try (var h = InProcessHarness.start(this::subjectOrNone, interceptor(List.of(), Map.of()))) {
            assertThatThrownBy(() -> h.call("x", bearer("no-es-un-jwt")))
                    .isInstanceOfSatisfying(StatusRuntimeException.class,
                            e -> assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.UNAUTHENTICATED));
        }
    }

    @Test
    void interceptCall_whenMethodIsPublic_thenPassesWithoutToken() {
        try (var h = InProcessHarness.start(this::subjectOrNone,
                interceptor(List.of(EchoService.SERVICE + "/*"), Map.of()))) {
            assertThat(h.call("x")).isEqualTo("none");
        }
    }

    @Test
    void interceptCall_whenScopeMissing_thenPermissionDenied() {
        var scopes = Map.of(EchoService.SERVICE, List.of("orders:write"));
        try (var h = InProcessHarness.start(this::subjectOrNone, interceptor(List.of(), scopes))) {
            String token = Jwts.token("user-42", "orders:read", Duration.ofMinutes(5));

            assertThatThrownBy(() -> h.call("x", bearer(token)))
                    .isInstanceOfSatisfying(StatusRuntimeException.class,
                            e -> assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.PERMISSION_DENIED));
        }
    }

    @Test
    void interceptCall_whenScopePresent_thenPasses() {
        var scopes = Map.of(EchoService.FULL_METHOD, List.of("orders:read"));
        try (var h = InProcessHarness.start(this::subjectOrNone, interceptor(List.of(), scopes))) {
            String token = Jwts.token("user-42", "orders:read orders:write", Duration.ofMinutes(5));

            assertThat(h.call("x", bearer(token))).isEqualTo("user-42");
        }
    }

    @Test
    void bearerToken_whenCallAuthenticated_thenAvailableForOutgoingCalls() {
        try (var h = InProcessHarness.start(ignored -> GrpcCallerContext.bearerToken().orElse("none"),
                interceptor(List.of(), Map.of()))) {
            String token = Jwts.token("user-42", "a", Duration.ofMinutes(5));

            assertThat(h.call("x", bearer(token))).isEqualTo(token);
        }
    }
}
