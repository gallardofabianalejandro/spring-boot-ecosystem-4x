package com.nacionservicios.emv.grpc.support;

import io.grpc.MethodDescriptor;
import io.grpc.ServerServiceDefinition;
import io.grpc.stub.ServerCalls;
import io.grpc.stub.StreamObserver;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.function.Function;

/** Servicio unario de prueba sin codigo generado: String a String con marshaller hecho a mano. */
public final class EchoService {

    public static final String SERVICE = "test.Echo";
    public static final String METHOD = "Call";
    public static final String FULL_METHOD = SERVICE + "/" + METHOD;

    public static final MethodDescriptor.Marshaller<String> UTF8 = new MethodDescriptor.Marshaller<>() {
        @Override
        public InputStream stream(String value) {
            return new ByteArrayInputStream(value.getBytes(StandardCharsets.UTF_8));
        }

        @Override
        public String parse(InputStream stream) {
            try {
                return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            } catch (java.io.IOException e) {
                throw new IllegalStateException(e);
            }
        }
    };

    public static final MethodDescriptor<String, String> DESCRIPTOR = MethodDescriptor.<String, String>newBuilder()
            .setType(MethodDescriptor.MethodType.UNARY)
            .setFullMethodName(FULL_METHOD)
            .setRequestMarshaller(UTF8)
            .setResponseMarshaller(UTF8)
            .build();

    private EchoService() {
    }

    public static ServerServiceDefinition definition(Function<String, String> logic) {
        return ServerServiceDefinition.builder(SERVICE)
                .addMethod(DESCRIPTOR, ServerCalls.asyncUnaryCall(
                        (String request, StreamObserver<String> observer) -> {
                            observer.onNext(logic.apply(request));
                            observer.onCompleted();
                        }))
                .build();
    }
}
