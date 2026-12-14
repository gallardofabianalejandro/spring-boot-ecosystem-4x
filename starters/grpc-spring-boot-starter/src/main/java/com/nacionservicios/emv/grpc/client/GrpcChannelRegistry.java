package com.nacionservicios.emv.grpc.client;

import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import org.springframework.beans.factory.DisposableBean;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.function.Supplier;

/** Canales gRPC por nombre, creados al primer uso con deadline, request-id, token y retry de la configuracion. */
public class GrpcChannelRegistry implements DisposableBean {

    private final GrpcClientProperties properties;
    private final Supplier<String> tokenSupplier;
    private final Function<String, ManagedChannelBuilder<?>> builderFactory;
    private final Map<String, ManagedChannel> channels = new ConcurrentHashMap<>();

    public GrpcChannelRegistry(GrpcClientProperties properties, Supplier<String> tokenSupplier,
                               Function<String, ManagedChannelBuilder<?>> builderFactory) {
        this.properties = properties;
        this.tokenSupplier = tokenSupplier;
        this.builderFactory = builderFactory;
    }

    public GrpcChannelRegistry(GrpcClientProperties properties, Supplier<String> tokenSupplier) {
        this(properties, tokenSupplier, ManagedChannelBuilder::forTarget);
    }

    public ManagedChannel channel(String name) {
        GrpcClientProperties.Channel config = properties.channels().get(name);
        if (config == null) {
            throw new IllegalArgumentException("No hay canal gRPC configurado: " + name);
        }
        return channels.computeIfAbsent(name, n -> build(config));
    }

    private ManagedChannel build(GrpcClientProperties.Channel config) {
        ManagedChannelBuilder<?> builder = builderFactory.apply(config.address());
        if (config.plaintext()) {
            builder.usePlaintext();
        }
        Duration deadline = config.deadline() != null ? config.deadline() : properties.defaultDeadline();
        builder.intercept(new GrpcClientInterceptor(tokenSupplier, deadline));
        if (config.retry().enabled()) {
            builder.enableRetry().defaultServiceConfig(RetryServiceConfig.of(config.retry()));
        }
        return builder.build();
    }

    @Override
    public void destroy() {
        channels.values().forEach(ManagedChannel::shutdown);
        channels.values().forEach(c -> {
            try {
                if (!c.awaitTermination(5, TimeUnit.SECONDS)) {
                    c.shutdownNow();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                c.shutdownNow();
            }
        });
        channels.clear();
    }
}
