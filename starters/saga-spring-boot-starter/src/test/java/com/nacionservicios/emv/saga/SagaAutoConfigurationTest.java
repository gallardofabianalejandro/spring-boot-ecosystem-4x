package com.nacionservicios.emv.saga;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

class SagaAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(SagaAutoConfiguration.class, SagaOperationsAutoConfiguration.class, JacksonAutoConfiguration.class));

    private ApplicationContextRunner withJdbc() {
        return runner.withBean(JdbcTemplate.class, () -> Mockito.mock(JdbcTemplate.class))
                .withBean(DataSource.class, () -> Mockito.mock(DataSource.class))
                .withBean(PlatformTransactionManager.class, () -> Mockito.mock(PlatformTransactionManager.class));
    }

    @Test
    void context_whenNoJdbc_thenInert() {
        runner.run(ctx -> assertThat(ctx).doesNotHaveBean(SagaOrchestrator.class));
    }

    @Test
    void context_whenJdbcAndDefinitions_thenOrchestratorAndRunnerAreCreatedAndRunnerStopsCleanly() {
        withJdbc().withBean("checkout", SagaDefinition.class,
                        () -> SagaDefinition.named("x", String.class).pivot("a", c -> c.data()).build())
                .withPropertyValues("app.infra.saga.poll-interval=1h")
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(SagaOrchestrator.class).hasSingleBean(SagaRunner.class);
                    var runner = ctx.getBean(SagaRunner.class);
                    runner.stop();
                    assertThat(runner.isRunning()).isFalse();
                });
    }

    @Test
    void context_whenMeterRegistryPresent_thenRegistersTheObserverAndTheGauges() {
        withJdbc().withBean(io.micrometer.core.instrument.MeterRegistry.class, io.micrometer.core.instrument.simple.SimpleMeterRegistry::new)
                .withPropertyValues("app.infra.saga.poll-interval=1h")
                .run(ctx -> assertThat(ctx).hasSingleBean(MicrometerSagaObserver.class).hasSingleBean(SagaGauges.class));
    }

    @Test
    void context_whenNoMeterRegistry_thenNoMetrics() {
        withJdbc().withPropertyValues("app.infra.saga.poll-interval=1h")
                .run(ctx -> assertThat(ctx).doesNotHaveBean(SagaObserver.class).doesNotHaveBean(SagaGauges.class));
    }

    @Test
    void context_whenActuatorHealthIsPresent_thenRegistersTheHealthIndicator() {
        withJdbc().withPropertyValues("app.infra.saga.poll-interval=1h")
                .run(ctx -> assertThat(ctx).hasSingleBean(SagaHealthIndicator.class));
    }

    @Test
    void context_whenActuatorHealthIsAbsent_thenNoHealthIndicator() {
        withJdbc().withClassLoader(new org.springframework.boot.test.context.FilteredClassLoader(
                        org.springframework.boot.health.contributor.HealthIndicator.class))
                .withPropertyValues("app.infra.saga.poll-interval=1h")
                .run(ctx -> assertThat(ctx).hasSingleBean(SagaOrchestrator.class).doesNotHaveBean(SagaHealthIndicator.class));
    }

    @Test
    void context_whenDisabled_thenNoBeans() {
        withJdbc().withPropertyValues("app.infra.saga.enabled=false")
                .run(ctx -> assertThat(ctx).doesNotHaveBean(SagaOrchestrator.class));
    }

    @Test
    void context_whenCustomOrchestrator_thenRespectsIt() {
        class Custom extends SagaOrchestrator {
            Custom() {
                super(Mockito.mock(JdbcTemplate.class), null, null, new SagaProperties(true, java.time.Duration.ofSeconds(1), 1,
                        java.time.Duration.ofSeconds(1), 1, java.time.Duration.ofSeconds(1), java.time.Duration.ofSeconds(1),
                        java.time.Duration.ofDays(30), java.time.Duration.ofHours(1), 500, 5),
                        java.time.Clock.systemUTC(), List.of());
            }
        }
        withJdbc().withBean(SagaOrchestrator.class, Custom::new)
                .run(ctx -> assertThat(ctx.getBean(SagaOrchestrator.class)).isInstanceOf(Custom.class));
    }

    @Test
    void definition_whenInvalid_thenFailsAtBuildTime() {
        var builder = SagaDefinition.named("bad", String.class).pivot("charge", c -> c.data());
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> builder.step("late", c -> c.data(), c -> { }))
                .isInstanceOf(IllegalArgumentException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> SagaDefinition.named("x", String.class).retryable("r", c -> c.data()))
                .isInstanceOf(IllegalArgumentException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> SagaDefinition.named("x", String.class).build())
                .isInstanceOf(IllegalStateException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> SagaDefinition.named("x", String.class)
                .step("a", c -> c.data(), c -> { }).step("a", c -> c.data(), c -> { }))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
