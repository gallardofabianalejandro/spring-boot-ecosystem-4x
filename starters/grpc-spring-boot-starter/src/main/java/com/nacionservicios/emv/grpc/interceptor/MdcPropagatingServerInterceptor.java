package com.nacionservicios.emv.grpc.interceptor;

import com.nacionservicios.emv.core.AppConstants;
import io.grpc.ForwardingServerCallListener;
import io.grpc.Metadata;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

import java.util.Map;

/**
 * Interceptor de gRPC que propaga el correlation-id desde metadata de requests
 * gRPC hacia el MDC.
 *
 * <p>Lee el metadata {@code x-request-id} del request gRPC (si existe) y lo
 * pone en el MDC bajo la clave {@code correlationId} (del core starter).
 * Al finalizar la llamada, restaura el contexto de MDC previo.
 *
 * <p>Patrón idéntico al de MdcCorrelationIdFilter del core starter: restauración
 * en lugar de borrado, para no perder contextos puestos por interceptores previos.
 */
public class MdcPropagatingServerInterceptor implements ServerInterceptor {

    private static final Logger LOG = LoggerFactory.getLogger(MdcPropagatingServerInterceptor.class);
    private static final Metadata.Key<String> CORRELATION_ID_METADATA_KEY =
            Metadata.Key.of("x-request-id", Metadata.ASCII_STRING_MARSHALLER);

    @Override
    public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(
            ServerCall<ReqT, RespT> call,
            Metadata headers,
            ServerCallHandler<ReqT, RespT> next) {
        Map<String, String> previousContext = MDC.getCopyOfContextMap();
        try {
            String correlationId = headers.get(CORRELATION_ID_METADATA_KEY);
            if (correlationId != null && !correlationId.isBlank()) {
                MDC.put(AppConstants.Mdc.CORRELATION_ID, correlationId);
                LOG.debug("Propagated correlation-id from gRPC metadata: {}", correlationId);
            }
            ServerCall.Listener<ReqT> listener = next.startCall(call, headers);
            return new MdcAwareServerCallListener<>(listener, previousContext);
        } catch (Throwable e) {
            restoreMdc(previousContext);
            throw e;
        }
    }

    private void restoreMdc(Map<String, String> previousContext) {
        if (previousContext != null) {
            MDC.setContextMap(previousContext);
        } else {
            MDC.clear();
        }
    }

    /**
     * Wrapper de ServerCall.Listener que restaura el contexto de MDC al completar.
     */
    private static class MdcAwareServerCallListener<ReqT> extends ForwardingServerCallListener<ReqT> {
        private final ServerCall.Listener<ReqT> delegate;
        private final Map<String, String> previousContext;

        MdcAwareServerCallListener(ServerCall.Listener<ReqT> delegate, Map<String, String> previousContext) {
            this.delegate = delegate;
            this.previousContext = previousContext;
        }

        @Override
        protected ServerCall.Listener<ReqT> delegate() {
            return delegate;
        }

        @Override
        public void onCancel() {
            try {
                super.onCancel();
            } finally {
                restoreMdc(previousContext);
            }
        }

        @Override
        public void onComplete() {
            try {
                super.onComplete();
            } finally {
                restoreMdc(previousContext);
            }
        }

        private void restoreMdc(Map<String, String> previousContext) {
            if (previousContext != null) {
                MDC.setContextMap(previousContext);
            } else {
                MDC.clear();
            }
        }
    }
}
