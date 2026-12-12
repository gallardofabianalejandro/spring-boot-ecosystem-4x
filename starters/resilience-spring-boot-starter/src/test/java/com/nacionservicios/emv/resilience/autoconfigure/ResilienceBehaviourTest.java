package com.nacionservicios.emv.resilience.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;

/** La receta que usa un servicio: anotaciones de Resilience4j sobre un bean, con la configuracion en application.yml. */
class ResilienceBehaviourTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    ResilienceAutoConfiguration.class,
                    io.github.resilience4j.springboot.retry.autoconfigure.RetryAutoConfiguration.class,
                    io.github.resilience4j.springboot.circuitbreaker.autoconfigure.CircuitBreakerAutoConfiguration.class))
            .withUserConfiguration(Config.class)
            .withPropertyValues(
                    "resilience4j.retry.instances.remote.max-attempts=3",
                    "resilience4j.retry.instances.remote.wait-duration=1ms",
                    // Sin esto el reintento insiste contra un circuito abierto: cada intento falla igual y suma espera.
                    "resilience4j.retry.instances.remote.ignore-exceptions=io.github.resilience4j.circuitbreaker.CallNotPermittedException",
                    "resilience4j.circuitbreaker.instances.remote.sliding-window-size=4",
                    "resilience4j.circuitbreaker.instances.remote.minimum-number-of-calls=4",
                    "resilience4j.circuitbreaker.instances.remote.failure-rate-threshold=50",
                    "resilience4j.circuitbreaker.instances.remote.wait-duration-in-open-state=1m");

    @Test
    void retry_whenCallFailsTwiceThenWorks_thenCallerSeesTheResult() {
        runner.run(context -> {
            var remote = context.getBean(Remote.class);
            remote.failFirst(2);

            assertThat(remote.read()).isEqualTo("ok");
            assertThat(remote.calls()).isEqualTo(3);
        });
    }

    @Test
    void circuitBreaker_whenCallsKeepFailing_thenOpensAndStopsCallingTheRemote() {
        runner.run(context -> {
            var remote = context.getBean(Remote.class);
            remote.failFirst(1000);
            assertThatThrownBy(remote::read).isInstanceOf(IllegalStateException.class);
            // La segunda lectura completa la ventana de 4 llamadas: el circuito abre y el reintento ya no insiste.
            assertThatThrownBy(remote::read).isInstanceOf(CallNotPermittedException.class);
            var callsWhenOpened = remote.calls();

            assertThatThrownBy(remote::read).isInstanceOf(CallNotPermittedException.class);
            assertThat(remote.calls()).isEqualTo(callsWhenOpened);
        });
    }

    @Configuration
    @EnableAspectJAutoProxy
    static class Config {
        @Bean
        Remote remote() {
            return new Remote();
        }
    }

    static class Remote {
        private final AtomicInteger calls = new AtomicInteger();
        private volatile int failures;

        void failFirst(int count) {
            failures = count;
            calls.set(0);
        }

        int calls() {
            return calls.get();
        }

        @CircuitBreaker(name = "remote")
        @Retry(name = "remote")
        public String read() {
            if (calls.incrementAndGet() <= failures) {
                throw new IllegalStateException("remoto caido");
            }
            return "ok";
        }
    }
}
