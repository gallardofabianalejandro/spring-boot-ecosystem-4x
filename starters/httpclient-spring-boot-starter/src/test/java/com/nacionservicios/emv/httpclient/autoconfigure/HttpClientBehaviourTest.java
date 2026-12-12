package com.nacionservicios.emv.httpclient.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** Contra un servidor real (JDK): lo que el cliente de la plataforma hace de verdad, no solo que existan los beans. */
class HttpClientBehaviourTest {

    private final ApplicationContextRunner runner =
            new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(HttpClientAutoConfiguration.class));

    private HttpServer server;
    private final AtomicReference<String> authorization = new AtomicReference<>();
    private final AtomicReference<String> custom = new AtomicReference<>();
    private volatile long delayMillis;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/ping", exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            custom.set(exchange.getRequestHeaders().getFirst("X-From-Builder"));
            try {
                Thread.sleep(delayMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] body = "pong".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
        RequestContextHolder.resetRequestAttributes();
    }

    private String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/ping";
    }

    @Test
    void defaults_whenNothingConfigured_thenTimeoutsAreTwoAndThreeSeconds() {
        runner.run(context -> {
            var props = context.getBean(HttpClientPlatformProperties.class);
            assertThat(props.connectTimeout()).isEqualTo(Duration.ofSeconds(2));
            assertThat(props.readTimeout()).isEqualTo(Duration.ofSeconds(3));
            assertThat(props.relayAuthorization()).isFalse();
        });
    }

    @Test
    void get_whenServerAnswersBeforeTheTimeout_thenReturnsBody() {
        runner.run(context -> assertThat(context.getBean(RestClient.class).get().uri(url()).retrieve().body(String.class))
                .isEqualTo("pong"));
    }

    @Test
    void get_whenServerIsSlowerThanReadTimeout_thenFailsFast() {
        delayMillis = 1500;
        runner.withPropertyValues("app.infra.httpclient.read-timeout=300ms").run(context -> {
            var client = context.getBean(RestClient.class);
            var started = System.nanoTime();

            assertThatThrownBy(() -> client.get().uri(url()).retrieve().body(String.class))
                    .isInstanceOf(ResourceAccessException.class);
            assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofMillis(1400));
        });
    }

    @Test
    void get_whenRelayIsOffAndInboundRequestHasToken_thenTokenIsNotForwarded() {
        var inbound = new MockHttpServletRequest();
        inbound.addHeader("Authorization", "Bearer abc");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(inbound));
        runner.run(context -> {
            context.getBean(RestClient.class).get().uri(url()).retrieve().body(String.class);

            assertThat(authorization.get()).isNull();
        });
    }

    @Test
    void get_whenRelayIsOnAndInboundRequestHasToken_thenSameTokenIsForwarded() {
        var inbound = new MockHttpServletRequest();
        inbound.addHeader("Authorization", "Bearer abc");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(inbound));
        runner.withPropertyValues("app.infra.httpclient.relay-authorization=true").run(context -> {
            context.getBean(RestClient.class).get().uri(url()).retrieve().body(String.class);

            assertThat(authorization.get()).isEqualTo("Bearer abc");
        });
    }

    @Test
    void get_whenRelayIsOnButThereIsNoInboundRequest_thenNoHeaderAndNoFailure() {
        runner.withPropertyValues("app.infra.httpclient.relay-authorization=true").run(context -> {
            assertThat(context.getBean(RestClient.class).get().uri(url()).retrieve().body(String.class))
                    .isEqualTo("pong");
            assertThat(authorization.get()).isNull();
        });
    }

    @Test
    void httpClient_whenApplicationDefinesARestClientBuilder_thenItsCustomizationsApply() {
        runner.withUserConfiguration(BuilderConfig.class).run(context -> {
            context.getBean(RestClient.class).get().uri(url()).retrieve().body(String.class);

            assertThat(custom.get()).isEqualTo("yes");
        });
    }

    @Configuration
    static class BuilderConfig {
        @Bean
        RestClient.Builder restClientBuilder() {
            return RestClient.builder().defaultHeader("X-From-Builder", "yes");
        }
    }
}
