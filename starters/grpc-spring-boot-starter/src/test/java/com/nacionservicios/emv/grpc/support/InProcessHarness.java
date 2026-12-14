package com.nacionservicios.emv.grpc.support;

import io.grpc.CallOptions;
import io.grpc.ClientInterceptor;
import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.ServerInterceptor;
import io.grpc.ServerInterceptors;
import io.grpc.ServerServiceDefinition;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.ClientCalls;

import java.util.List;
import java.util.UUID;
import java.util.function.Function;

/** Servidor y canal en proceso: sin red, un servicio y los interceptores que se quieran probar. */
public final class InProcessHarness implements AutoCloseable {

    private final String name = "grpc-test-" + UUID.randomUUID();
    private final Server server;
    private final ManagedChannel channel;

    private InProcessHarness(ServerServiceDefinition service, List<ServerInterceptor> interceptors,
                             List<ClientInterceptor> clientInterceptors) {
        try {
            server = InProcessServerBuilder.forName(name).directExecutor()
                    .addService(ServerInterceptors.interceptForward(service, interceptors)).build().start();
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        channel = InProcessChannelBuilder.forName(name).directExecutor().intercept(clientInterceptors).build();
    }

    public static InProcessHarness start(Function<String, String> logic, ServerInterceptor... interceptors) {
        return new InProcessHarness(EchoService.definition(logic), List.of(interceptors), List.of());
    }

    public String name() {
        return name;
    }

    public ManagedChannel channel() {
        return channel;
    }

    public String call(String request) {
        return call(request, CallOptions.DEFAULT, List.of());
    }

    public String call(String request, ClientInterceptor... clientInterceptors) {
        return call(request, CallOptions.DEFAULT, List.of(clientInterceptors));
    }

    public String call(String request, CallOptions options, List<ClientInterceptor> clientInterceptors) {
        var intercepted = io.grpc.ClientInterceptors.intercept(channel, clientInterceptors);
        return ClientCalls.blockingUnaryCall(intercepted, EchoService.DESCRIPTOR, options, request);
    }

    @Override
    public void close() {
        channel.shutdownNow();
        server.shutdownNow();
    }
}
