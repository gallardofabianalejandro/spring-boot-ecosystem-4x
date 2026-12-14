package com.nacionservicios.emv.grpc.client;

import com.nacionservicios.emv.core.AppConstants;
import com.nacionservicios.emv.grpc.context.GrpcCallerContext;
import io.grpc.CallOptions;
import io.grpc.Channel;
import io.grpc.ClientCall;
import io.grpc.ClientInterceptor;
import io.grpc.ForwardingClientCall;
import io.grpc.Metadata;
import io.grpc.MethodDescriptor;
import org.slf4j.MDC;

import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/** Agrega x-request-id, authorization y un deadline por defecto a las llamadas salientes. */
public class GrpcClientInterceptor implements ClientInterceptor {

    private static final Metadata.Key<String> REQUEST_ID = Metadata.Key.of(
            AppConstants.CORRELATION_ID_HEADER.toLowerCase(Locale.ROOT), Metadata.ASCII_STRING_MARSHALLER);
    private static final Metadata.Key<String> AUTHORIZATION =
            Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER);
    private static final String BEARER = "Bearer ";

    private final Supplier<String> tokenSupplier;
    private final Duration defaultDeadline;

    public GrpcClientInterceptor(Supplier<String> tokenSupplier, Duration defaultDeadline) {
        this.tokenSupplier = tokenSupplier;
        this.defaultDeadline = defaultDeadline;
    }

    @Override
    public <ReqT, RespT> ClientCall<ReqT, RespT> interceptCall(
            MethodDescriptor<ReqT, RespT> method, CallOptions options, Channel next) {
        CallOptions effective = options;
        if (options.getDeadline() == null && defaultDeadline != null && defaultDeadline.isPositive()) {
            effective = options.withDeadlineAfter(defaultDeadline.toMillis(), TimeUnit.MILLISECONDS);
        }
        return new ForwardingClientCall.SimpleForwardingClientCall<>(next.newCall(method, effective)) {
            @Override
            public void start(Listener<RespT> listener, Metadata headers) {
                addRequestId(headers);
                addAuthorization(headers);
                super.start(listener, headers);
            }
        };
    }

    private void addRequestId(Metadata headers) {
        String id = MDC.get(AppConstants.Mdc.CORRELATION_ID);
        if (id != null && !id.isBlank() && !headers.containsKey(REQUEST_ID)) {
            headers.put(REQUEST_ID, id.replaceAll(AppConstants.CORRELATION_ID_SANITIZE_REGEX, ""));
        }
    }

    private void addAuthorization(Metadata headers) {
        if (headers.containsKey(AUTHORIZATION)) {
            return;
        }
        String token = tokenSupplier != null ? tokenSupplier.get() : null;
        if (token == null || token.isBlank()) {
            token = GrpcCallerContext.bearerToken().orElse(null);
        }
        if (token != null && !token.isBlank()) {
            headers.put(AUTHORIZATION, token.regionMatches(true, 0, BEARER, 0, BEARER.length()) ? token : BEARER + token);
        }
    }
}
