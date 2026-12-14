package com.nacionservicios.emv.grpc.interceptor;

import com.nacionservicios.emv.grpc.context.GrpcCallerContext;
import com.nacionservicios.emv.grpc.context.GrpcIdempotency;
import io.grpc.Context;
import io.grpc.Contexts;
import io.grpc.Metadata;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;

/** Deja la {@code idempotency-key} entrante en el contexto de la llamada para que el handler la lea. */
public class IdempotencyKeyServerInterceptor implements ServerInterceptor {

    @Override
    public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(
            ServerCall<ReqT, RespT> call, Metadata headers, ServerCallHandler<ReqT, RespT> next) {
        Context context = GrpcIdempotency.read(headers)
                .map(key -> Context.current().withValue(GrpcCallerContext.IDEMPOTENCY_KEY, key))
                .orElseGet(Context::current);
        return Contexts.interceptCall(context, call, headers, next);
    }
}
