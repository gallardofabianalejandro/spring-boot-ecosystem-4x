package com.nacionservicios.emv.grpc.client;

import com.nacionservicios.emv.grpc.autoconfigure.GrpcPlatformProperties;
import com.nacionservicios.emv.grpc.error.ErrorMappingServerInterceptor;
import com.nacionservicios.emv.grpc.support.EchoService;
import com.nacionservicios.emv.grpc.support.InProcessHarness;
import io.grpc.ManagedChannel;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.stub.ClientCalls;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GrpcChannelRegistryTest {

    private static GrpcClientProperties props(String address, GrpcClientProperties.Retry retry, Duration deadline) {
        var channel = new GrpcClientProperties.Channel(address, true, deadline, retry);
        return new GrpcClientProperties(true, Duration.ofSeconds(2), Map.of("pagos", channel));
    }

    private static GrpcClientProperties.Retry retry(boolean enabled, int attempts) {
        return new GrpcClientProperties.Retry(enabled, attempts, Duration.ofMillis(10), Duration.ofMillis(50), 2.0);
    }

    @Test
    void channel_whenRetryEnabledAndServerFailsOnceWithUnavailable_thenCallSucceeds() {
        var calls = new AtomicInteger();
        try (var h = InProcessHarness.start(x -> {
            if (calls.incrementAndGet() == 1) {
                throw Status.UNAVAILABLE.asRuntimeException();
            }
            return "ok";
        }, new ErrorMappingServerInterceptor(List.of(), null))) {
            var registry = new GrpcChannelRegistry(props(h.name(), retry(true, 3), null), null,
                    InProcessChannelBuilder::forName);

            assertThat(call(registry.channel("pagos"))).isEqualTo("ok");
            assertThat(calls).hasValue(2);
            registry.destroy();
        }
    }

    @Test
    void channel_whenRetryDisabled_thenUnavailableSurfacesAfterOneAttempt() {
        var calls = new AtomicInteger();
        try (var h = InProcessHarness.start(x -> {
            calls.incrementAndGet();
            throw Status.UNAVAILABLE.asRuntimeException();
        }, new ErrorMappingServerInterceptor(List.of(), null))) {
            var registry = new GrpcChannelRegistry(props(h.name(), retry(false, 3), null), null,
                    InProcessChannelBuilder::forName);

            assertThatThrownBy(() -> call(registry.channel("pagos"))).isInstanceOfSatisfying(
                    StatusRuntimeException.class, e -> assertThat(e.getStatus().getCode())
                            .isEqualTo(Status.Code.UNAVAILABLE));
            assertThat(calls).hasValue(1);
            registry.destroy();
        }
    }

    @Test
    void channel_whenServerFailsWithOtherCode_thenNoRetry() {
        var calls = new AtomicInteger();
        try (var h = InProcessHarness.start(x -> {
            calls.incrementAndGet();
            throw Status.INTERNAL.asRuntimeException();
        }, new ErrorMappingServerInterceptor(List.of(), null))) {
            var registry = new GrpcChannelRegistry(props(h.name(), retry(true, 3), null), null,
                    InProcessChannelBuilder::forName);

            assertThatThrownBy(() -> call(registry.channel("pagos"))).isInstanceOf(StatusRuntimeException.class);
            assertThat(calls).hasValue(1);
            registry.destroy();
        }
    }

    @Test
    void channel_whenUnknownName_thenIllegalArgument() {
        var registry = new GrpcChannelRegistry(props("x", retry(false, 3), null), null,
                InProcessChannelBuilder::forName);

        assertThatThrownBy(() -> registry.channel("otro")).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("otro");
    }

    @Test
    void channel_whenCalledTwice_thenSameInstance() {
        try (var h = InProcessHarness.start(x -> "ok")) {
            var registry = new GrpcChannelRegistry(props(h.name(), retry(false, 3), null), null,
                    InProcessChannelBuilder::forName);

            assertThat(registry.channel("pagos")).isSameAs(registry.channel("pagos"));
            registry.destroy();
        }
    }

    @Test
    void retryServiceConfig_declaresOnlyUnavailableAsRetryable() {
        var config = RetryServiceConfig.of(retry(true, 4));

        assertThat(config.toString()).contains("UNAVAILABLE").contains("maxAttempts=4.0").contains("0.010000000s");
        assertThat(config.toString()).doesNotContain("DEADLINE_EXCEEDED");
    }

    @Test
    void propertiesRecord_hasSafeDefaults() {
        var p = new GrpcPlatformProperties(true, true, true, null, null, null);

        assertThat(p.client().defaultDeadline()).isEqualTo(Duration.ofSeconds(2));
        assertThat(p.client().channels()).isEmpty();
        assertThat(p.auth().publicMethods()).contains("grpc.health.v1.Health/*");
    }

    private static String call(ManagedChannel channel) {
        return ClientCalls.blockingUnaryCall(channel, EchoService.DESCRIPTOR, io.grpc.CallOptions.DEFAULT, "x");
    }
}
