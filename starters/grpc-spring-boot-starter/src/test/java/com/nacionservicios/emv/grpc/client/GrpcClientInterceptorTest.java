package com.nacionservicios.emv.grpc.client;

import com.nacionservicios.emv.core.AppConstants;
import com.nacionservicios.emv.grpc.support.EchoService;
import com.nacionservicios.emv.grpc.support.InProcessHarness;
import io.grpc.CallOptions;
import io.grpc.Channel;
import io.grpc.ClientCall;
import io.grpc.ClientInterceptor;
import io.grpc.ForwardingClientCall;
import io.grpc.Metadata;
import io.grpc.MethodDescriptor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class GrpcClientInterceptorTest {

    private static final Metadata.Key<String> REQUEST_ID =
            Metadata.Key.of("x-request-id", Metadata.ASCII_STRING_MARSHALLER);
    private static final Metadata.Key<String> AUTHORIZATION =
            Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER);

    private final AtomicReference<Metadata> sentHeaders = new AtomicReference<>();
    private final AtomicReference<CallOptions> sentOptions = new AtomicReference<>();

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    /** Se ubica despues del interceptor bajo prueba: ve lo que realmente sale por el canal. */
    private final ClientInterceptor capture = new ClientInterceptor() {
        @Override
        public <ReqT, RespT> ClientCall<ReqT, RespT> interceptCall(
                MethodDescriptor<ReqT, RespT> method, CallOptions options, Channel next) {
            sentOptions.set(options);
            return new ForwardingClientCall.SimpleForwardingClientCall<>(next.newCall(method, options)) {
                @Override
                public void start(Listener<RespT> listener, Metadata headers) {
                    sentHeaders.set(headers);
                    super.start(listener, headers);
                }
            };
        }
    };

    private String callThrough(GrpcClientInterceptor interceptor, CallOptions options) {
        try (var h = InProcessHarness.start(String::toUpperCase)) {
            // intercept aplica el ultimo primero: el interceptor bajo prueba corre antes que capture
            return h.call("hola", options, List.of(capture, interceptor));
        }
    }

    @Test
    void interceptCall_whenMdcHasCorrelationId_thenSendsRequestId() {
        MDC.put(AppConstants.Mdc.CORRELATION_ID, "corr-9");

        callThrough(new GrpcClientInterceptor(null, Duration.ofSeconds(2)), CallOptions.DEFAULT);

        assertThat(sentHeaders.get().get(REQUEST_ID)).isEqualTo("corr-9");
    }

    @Test
    void interceptCall_whenNoCorrelationInMdc_thenNoRequestId() {
        callThrough(new GrpcClientInterceptor(null, Duration.ofSeconds(2)), CallOptions.DEFAULT);

        assertThat(sentHeaders.get().containsKey(REQUEST_ID)).isFalse();
    }

    @Test
    void interceptCall_whenTokenSupplierGiven_thenSendsBearer() {
        callThrough(new GrpcClientInterceptor(() -> "tok-1", Duration.ofSeconds(2)), CallOptions.DEFAULT);

        assertThat(sentHeaders.get().get(AUTHORIZATION)).isEqualTo("Bearer tok-1");
    }

    @Test
    void interceptCall_whenSupplierAlreadyReturnsBearer_thenDoesNotDuplicatePrefix() {
        callThrough(new GrpcClientInterceptor(() -> "Bearer tok-1", Duration.ofSeconds(2)), CallOptions.DEFAULT);

        assertThat(sentHeaders.get().get(AUTHORIZATION)).isEqualTo("Bearer tok-1");
    }

    @Test
    void interceptCall_whenNoSupplierAndNoIncomingCall_thenNoAuthorization() {
        callThrough(new GrpcClientInterceptor(null, Duration.ofSeconds(2)), CallOptions.DEFAULT);

        assertThat(sentHeaders.get().containsKey(AUTHORIZATION)).isFalse();
    }

    @Test
    void interceptCall_whenNoDeadlineInCall_thenAppliesDefault() {
        callThrough(new GrpcClientInterceptor(null, Duration.ofSeconds(2)), CallOptions.DEFAULT);

        var deadline = sentOptions.get().getDeadline();
        assertThat(deadline).isNotNull();
        assertThat(deadline.timeRemaining(TimeUnit.MILLISECONDS)).isBetween(1_000L, 2_000L);
    }

    @Test
    void interceptCall_whenCallBringsDeadline_thenKeepsIt() {
        var own = CallOptions.DEFAULT.withDeadlineAfter(30, TimeUnit.SECONDS);

        callThrough(new GrpcClientInterceptor(null, Duration.ofSeconds(2)), own);

        assertThat(sentOptions.get().getDeadline().timeRemaining(TimeUnit.SECONDS)).isGreaterThan(10);
    }

    @Test
    void interceptCall_whenDefaultDeadlineZero_thenNoDeadline() {
        callThrough(new GrpcClientInterceptor(null, Duration.ZERO), CallOptions.DEFAULT);

        assertThat(sentOptions.get().getDeadline()).isNull();
    }

    @Test
    void interceptCall_whenInsideAuthenticatedServerCall_thenForwardsIncomingToken() {
        // el servidor interno reenvia: el contexto entrante lleva el token que el JWT interceptor registro
        io.grpc.Context ctx = io.grpc.Context.current().withValue(
                com.nacionservicios.emv.grpc.context.GrpcCallerContext.CALLER,
                new com.nacionservicios.emv.grpc.context.GrpcCallerContext.Caller(
                        "u", java.util.Map.of(), java.util.Set.of(), "incoming-tok"));

        ctx.run(() -> callThrough(new GrpcClientInterceptor(null, Duration.ofSeconds(2)), CallOptions.DEFAULT));

        assertThat(sentHeaders.get().get(AUTHORIZATION)).isEqualTo("Bearer incoming-tok");
        assertThat(EchoService.SERVICE).isNotBlank();
    }
}
