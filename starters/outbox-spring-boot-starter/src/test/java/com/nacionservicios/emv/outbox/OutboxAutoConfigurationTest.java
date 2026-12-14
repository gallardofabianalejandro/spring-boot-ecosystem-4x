package com.nacionservicios.emv.outbox;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

class OutboxAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(OutboxAutoConfiguration.class));

    private ApplicationContextRunner withJdbc() {
        return runner.withBean(JdbcTemplate.class, () -> Mockito.mock(JdbcTemplate.class))
                .withBean(DataSource.class, () -> Mockito.mock(DataSource.class))
                .withBean(PlatformTransactionManager.class, () -> Mockito.mock(PlatformTransactionManager.class));
    }

    @Test
    void context_whenNoJdbcTemplate_thenOutboxIsInert() {
        runner.run(ctx -> assertThat(ctx).doesNotHaveBean(OutboxRecorder.class));
    }

    @Test
    void context_whenJdbcAndNoSink_thenRecorderYesRelayNo() {
        withJdbc().run(ctx -> {
            assertThat(ctx).hasSingleBean(OutboxRecorder.class);
            assertThat(ctx).doesNotHaveBean(OutboxRelay.class);
        });
    }

    @Test
    void context_whenSinkPresent_thenRelayAndRunnerAreCreatedAndRunnerStopsCleanly() {
        withJdbc().withBean(OutboxSink.class, () -> msg -> { })
                .withPropertyValues("app.infra.outbox.poll-interval=1h")
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(OutboxRelay.class).hasSingleBean(OutboxRelayRunner.class);
                    var runner = ctx.getBean(OutboxRelayRunner.class);
                    runner.stop();
                    assertThat(runner.isRunning()).isFalse();
                });
    }

    @Test
    void context_whenBootJacksonIsPresent_thenOutboxEventsIsCreatedWithTheJsonSerializer() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(OutboxAutoConfiguration.class,
                        org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration.class))
                .withBean(JdbcTemplate.class, () -> Mockito.mock(JdbcTemplate.class))
                .withBean(DataSource.class, () -> Mockito.mock(DataSource.class))
                .run(ctx -> assertThat(ctx).hasSingleBean(OutboxEvents.class).hasSingleBean(PayloadSerializer.class));
    }

    @Test
    void context_whenDisabled_thenNoBeans() {
        withJdbc().withPropertyValues("app.infra.outbox.enabled=false")
                .run(ctx -> assertThat(ctx).doesNotHaveBean(OutboxRecorder.class));
    }

    @Test
    void context_whenCustomRecorder_thenRespectsIt() {
        class Custom extends OutboxRecorder {
            Custom() {
                super(Mockito.mock(JdbcTemplate.class), "outbox_events", () -> null, java.time.Clock.systemUTC());
            }
        }
        withJdbc().withBean(OutboxRecorder.class, Custom::new)
                .run(ctx -> assertThat(ctx.getBean(OutboxRecorder.class)).isInstanceOf(Custom.class));
    }

    @Test
    void backoff_whenAttemptsGrow_thenDoublesUpToMax() {
        var props = new OutboxProperties(true, "outbox_events", Duration.ofMillis(100), 10, 8,
                Duration.ofSeconds(1), Duration.ofSeconds(10), Duration.ofDays(7));
        var relay = new OutboxRelay(Mockito.mock(JdbcTemplate.class), null, m -> { }, props, java.time.Clock.systemUTC());
        assertThat(relay.backoff(1)).isEqualTo(Duration.ofSeconds(1));
        assertThat(relay.backoff(3)).isEqualTo(Duration.ofSeconds(4));
        assertThat(relay.backoff(10)).isEqualTo(Duration.ofSeconds(10));
    }

    @Test
    void autoConfiguration_whenDeclaringOrder_thenDoesNotNameAnyBroker() {
        var annotation = org.springframework.core.annotation.MergedAnnotations.from(OutboxAutoConfiguration.class)
                .get(org.springframework.boot.autoconfigure.AutoConfiguration.class);

        assertThat(annotation.getStringArray("afterName"))
                .noneMatch(name -> name.startsWith("com.nacionservicios.emv."));
    }
}
