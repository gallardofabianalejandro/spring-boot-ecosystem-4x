package com.nacionservicios.emv.grpc.error;

import com.google.protobuf.Any;
import com.google.rpc.ErrorInfo;
import io.grpc.ForwardingServerCall;
import io.grpc.ForwardingServerCallListener;
import io.grpc.Metadata;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import io.grpc.Status;
import io.grpc.StatusException;
import io.grpc.StatusRuntimeException;
import io.grpc.protobuf.StatusProto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/** Cierra la llamada con Status + ErrorInfo para excepciones de dominio e INTERNAL opaco para el resto. */
public class ErrorMappingServerInterceptor implements ServerInterceptor {

    private static final Logger LOG = LoggerFactory.getLogger(ErrorMappingServerInterceptor.class);
    private static final int MAX_DESCRIPTION = 200;

    private final List<DomainErrorMapping> mappings;
    private final String domainName;

    /** {@code domainName} nulo usa el nombre del servicio gRPC como {@code ErrorInfo.domain}. */
    public ErrorMappingServerInterceptor(List<DomainErrorMapping> mappings, String domainName) {
        this.mappings = mappings;
        this.domainName = domainName;
    }

    @Override
    public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(
            ServerCall<ReqT, RespT> call, Metadata headers, ServerCallHandler<ReqT, RespT> next) {
        var guarded = new GuardedCall<>(call);
        ServerCall.Listener<ReqT> delegate;
        try {
            delegate = next.startCall(guarded, headers);
        } catch (RuntimeException e) {
            guarded.fail(e);
            return new ServerCall.Listener<>() {
            };
        }
        return new ForwardingServerCallListener.SimpleForwardingServerCallListener<>(delegate) {
            @Override
            public void onMessage(ReqT message) {
                guard(() -> super.onMessage(message));
            }

            @Override
            public void onHalfClose() {
                guard(super::onHalfClose);
            }

            @Override
            public void onReady() {
                guard(super::onReady);
            }

            private void guard(Runnable action) {
                try {
                    action.run();
                } catch (RuntimeException e) {
                    guarded.fail(e);
                }
            }
        };
    }

    private final class GuardedCall<ReqT, RespT> extends ForwardingServerCall.SimpleForwardingServerCall<ReqT, RespT> {
        private boolean closed;

        GuardedCall(ServerCall<ReqT, RespT> delegate) {
            super(delegate);
        }

        @Override
        public void close(Status status, Metadata trailers) {
            if (closed) {
                return;
            }
            closed = true;
            if (status.getCode() == Status.Code.UNKNOWN && status.getCause() != null) {
                translate(status.getCause());
                return;
            }
            super.close(status, trailers);
        }

        void fail(Throwable error) {
            if (closed) {
                return;
            }
            closed = true;
            translate(error);
        }

        private void translate(Throwable error) {
            if (error instanceof StatusRuntimeException sre) {
                delegate().close(sre.getStatus(), sre.getTrailers() != null ? sre.getTrailers() : new Metadata());
                return;
            }
            if (error instanceof StatusException se) {
                delegate().close(se.getStatus(), se.getTrailers() != null ? se.getTrailers() : new Metadata());
                return;
            }
            String service = delegate().getMethodDescriptor().getServiceName();
            var mapped = mappings.stream().map(m -> m.map(error)).flatMap(java.util.Optional::stream).findFirst();
            if (mapped.isEmpty()) {
                LOG.error("Unmapped exception in gRPC call {}", delegate().getMethodDescriptor().getFullMethodName(),
                        error);
                delegate().close(Status.INTERNAL.withDescription("Internal error"), new Metadata());
                return;
            }
            MappedError m = mapped.get();
            String message = truncate(m.message());
            var info = ErrorInfo.newBuilder().setReason(m.reason())
                    .setDomain(domainName != null ? domainName : service).build();
            var rpc = com.google.rpc.Status.newBuilder().setCode(m.code().value()).setMessage(message)
                    .addDetails(Any.pack(info)).build();
            StatusRuntimeException ex = StatusProto.toStatusRuntimeException(rpc);
            delegate().close(ex.getStatus(), ex.getTrailers());
        }
    }

    private static String truncate(String message) {
        if (message == null) {
            return "";
        }
        return message.length() > MAX_DESCRIPTION ? message.substring(0, MAX_DESCRIPTION) : message;
    }
}
