package com.nacionservicios.emv.saga;

import static org.assertj.core.api.Assertions.assertThat;

import com.nacionservicios.emv.outbox.OutboxMessage;
import com.nacionservicios.emv.outbox.OutboxRecorder;
import com.zaxxer.hikari.HikariDataSource;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.json.JsonMapper;

@Testcontainers
class SagaIntegrationTest {

    record Order(String id, int reserved, boolean paid, String note) {
        Order with(int reserved, boolean paid, String note) {
            return new Order(id, reserved, paid, note);
        }
    }

    static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-12-13T12:00:00Z");

        void advance(Duration d) {
            now = now.plus(d);
        }

        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        public Clock withZone(ZoneId zone) {
            return this;
        }

        public Instant instant() {
            return now;
        }
    }

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(DockerImageName.parse("postgres:16-alpine"));

    private static HikariDataSource dataSource;

    private MutableClock clock;
    private JdbcTemplate jdbc;
    private final List<String> calls = Collections.synchronizedList(new ArrayList<>());
    private final SagaProperties props = new SagaProperties(true, Duration.ofMillis(500), 10, Duration.ofSeconds(30), 3,
            Duration.ofSeconds(1), Duration.ofSeconds(30), Duration.ofDays(30), Duration.ofHours(1), 500, 5);

    @BeforeAll
    static void schema() throws Exception {
        dataSource = new HikariDataSource();
        dataSource.setJdbcUrl(POSTGRES.getJdbcUrl());
        dataSource.setUsername(POSTGRES.getUsername());
        dataSource.setPassword(POSTGRES.getPassword());
        dataSource.setMaximumPoolSize(16);
        dataSource.setAutoCommit(false);
        var sql = new String(SagaIntegrationTest.class.getResourceAsStream("/db/saga/saga_tables.sql").readAllBytes());
        new TransactionTemplate(new DataSourceTransactionManager(dataSource)).executeWithoutResult(s -> new JdbcTemplate(dataSource).execute(sql));
    }

    @AfterAll
    static void close() {
        dataSource.close();
    }

    @BeforeEach
    void clean() {
        clock = new MutableClock();
        jdbc = new JdbcTemplate(dataSource);
        new TransactionTemplate(new DataSourceTransactionManager(dataSource)).executeWithoutResult(s -> {
            jdbc.execute("DELETE FROM saga_step_log");
            jdbc.execute("DELETE FROM saga_instances");
        });
        calls.clear();
    }

    private SagaOrchestrator orchestrator(SagaDefinition<?>... defs) {
        return new SagaOrchestrator(jdbc, new TransactionTemplate(new DataSourceTransactionManager(dataSource)),
                JsonMapper.builder().build(), props, clock, List.of(defs));
    }

    private final List<String> observed = Collections.synchronizedList(new ArrayList<>());

    private SagaOrchestrator observedOrchestrator(SagaDefinition<?>... defs) {
        return new SagaOrchestrator(jdbc, new TransactionTemplate(new DataSourceTransactionManager(dataSource)),
                JsonMapper.builder().build(), props, clock, List.of(defs),
                (type, step, kind, outcome, took) -> observed.add(type + "/" + step + "/" + kind + "/" + outcome));
    }

    private void runUntilIdle(SagaOrchestrator o) {
        for (int i = 0; i < 50 && o.runDue() > 0; i++) {
            // sigue mientras haya trabajo vencido
        }
    }

    private SagaView view(SagaOrchestrator o, UUID id) {
        return o.find(id).orElseThrow();
    }

    private SagaDefinition.Builder<Order> checkout() {
        return SagaDefinition.named("checkout", Order.class)
                .step("reserve", c -> {
                    calls.add("reserve");
                    return c.data().with(5, false, "reserved");
                }, c -> calls.add("release"))
                .step("charge", c -> {
                    calls.add("charge");
                    return c.data().with(c.data().reserved(), true, "charged");
                }, c -> calls.add("refund"));
    }

    @Test
    void runDue_whenStepOutlivesItsLease_thenTheLeaseIsRenewedAndNobodyElseTakesIt() {
        var shortLease = new SagaProperties(true, Duration.ofMillis(500), 10, Duration.ofMillis(300), 3,
                Duration.ofSeconds(1), Duration.ofSeconds(30), Duration.ofDays(30), Duration.ofHours(1), 500, 5);
        var tx = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        var other = new AtomicReference<SagaOrchestrator>();
        var def = SagaDefinition.named("long", Order.class).step("work", c -> {
            calls.add("worker1");
            clock.advance(Duration.ofMillis(200));
            Instant wanted = clock.instant().plusMillis(200);
            long deadline = System.nanoTime() + Duration.ofSeconds(3).toNanos();
            while (System.nanoTime() < deadline && tx.execute(s -> jdbc.queryForObject(
                    "SELECT locked_until FROM saga_instances WHERE type = 'long'", java.sql.Timestamp.class))
                    .toInstant().isBefore(wanted)) {
                java.util.concurrent.locks.LockSupport.parkNanos(Duration.ofMillis(20).toNanos());
            }
            clock.advance(Duration.ofMillis(200));
            other.get().runDue();
            return c.data();
        }, c -> { }).build();
        var o = new SagaOrchestrator(jdbc, tx, JsonMapper.builder().build(), shortLease, clock, List.of(def));
        other.set(new SagaOrchestrator(jdbc, tx, JsonMapper.builder().build(), shortLease, clock,
                List.of(SagaDefinition.named("long", Order.class).step("work", c -> {
                    calls.add("worker2");
                    return c.data();
                }, c -> { }).build())));
        o.start(def, "o-1", new Order("o-1", 0, false, "new"));

        o.runDue();

        assertThat(calls).containsExactly("worker1");
    }

    @Test
    void runDue_whenBatchRunsLongerThanTheLease_thenNoStepRunsTwice() {
        var other = new AtomicReference<SagaOrchestrator>();
        var def = SagaDefinition.named("slow", Order.class).step("work", c -> {
            calls.add(c.data().id());
            clock.advance(Duration.ofSeconds(20));
            other.get().runDue();
            return c.data();
        }, c -> { }).build();
        var o = orchestrator(def);
        other.set(orchestrator(SagaDefinition.named("slow", Order.class).step("work", c -> {
            calls.add(c.data().id());
            return c.data();
        }, c -> { }).build()));
        for (int i = 0; i < 3; i++) {
            o.start(def, "o-" + i, new Order("o-" + i, 0, false, "new"));
        }

        runUntilIdle(o);

        assertThat(calls).containsExactlyInAnyOrder("o-0", "o-1", "o-2");
    }

    @Test
    void run_whenAllStepsSucceed_thenCompletesInOrderWithTheFinalData() {
        var def = checkout().step("confirm", c -> {
            calls.add("confirm");
            return c.data();
        }, c -> calls.add("cancel")).build();
        var o = orchestrator(def);
        var id = o.start(def, "o-1", new Order("o-1", 0, false, "new"));

        runUntilIdle(o);

        assertThat(view(o, id).status()).isEqualTo(SagaStatus.COMPLETED);
        assertThat(calls).containsExactly("reserve", "charge", "confirm");
        assertThat(o.data(def, id).note()).isEqualTo("charged");
        assertThat(o.history(id)).extracting(SagaLogEntry::step, SagaLogEntry::outcome)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("reserve", "OK"),
                        org.assertj.core.groups.Tuple.tuple("charge", "OK"),
                        org.assertj.core.groups.Tuple.tuple("confirm", "OK"));
    }

    @Test
    void run_whenBusinessFailureInStepN_thenCompensatesPreviousStepsInReverseOrderAndNotTheFailedOne() {
        var def = checkout().step("confirm", c -> {
            calls.add("confirm");
            throw new SagaStepFailedException("sin cupo");
        }, c -> calls.add("cancel")).build();
        var o = orchestrator(def);
        var id = o.start(def, "o-1", new Order("o-1", 0, false, "new"));

        runUntilIdle(o);

        assertThat(view(o, id).status()).isEqualTo(SagaStatus.COMPENSATED);
        assertThat(calls).containsExactly("reserve", "charge", "confirm", "refund", "release");
        assertThat(view(o, id).lastError()).contains("sin cupo");
    }

    @Test
    void run_whenCompensating_thenTheCompensationReceivesTheFailureReason() {
        var reasons = new ArrayList<String>();
        var def = SagaDefinition.named("r", Order.class)
                .step("reserve", c -> c.data(), c -> reasons.add(c.failure()))
                .step("charge", c -> {
                    throw new SagaStepFailedException("tarjeta rechazada");
                }, c -> { }).build();
        var o = orchestrator(def);
        o.start(def, "o-1", new Order("o-1", 0, false, "new"));

        runUntilIdle(o);

        assertThat(reasons).containsExactly("tarjeta rechazada");
    }

    @Test
    void run_whenTransientFailure_thenRetriesWithBackoffAndFinishes() {
        var failures = new AtomicInteger(2);
        var def = SagaDefinition.named("t", Order.class).step("flaky", c -> {
            calls.add("flaky");
            if (failures.getAndDecrement() > 0) {
                throw new IllegalStateException("timeout de red");
            }
            return c.data();
        }, c -> calls.add("undo")).build();
        var o = orchestrator(def);
        var id = o.start(def, "o-1", new Order("o-1", 0, false, "new"));

        assertThat(o.runDue()).isEqualTo(1);
        assertThat(view(o, id).status()).isEqualTo(SagaStatus.RUNNING);
        assertThat(view(o, id).attempts()).isEqualTo(1);
        assertThat(o.runDue()).as("todavia en backoff").isZero();

        clock.advance(Duration.ofSeconds(1));
        assertThat(o.runDue()).isEqualTo(1);
        assertThat(o.runDue()).as("segundo backoff de 2 s").isZero();
        clock.advance(Duration.ofSeconds(2));
        runUntilIdle(o);

        assertThat(view(o, id).status()).isEqualTo(SagaStatus.COMPLETED);
        assertThat(calls).containsExactly("flaky", "flaky", "flaky");
    }

    @Test
    void run_whenTransientFailuresExhaustedBeforeThePivot_thenCompensates() {
        var def = checkout().step("always-down", c -> {
            throw new IllegalStateException("caido");
        }, c -> calls.add("undo-always-down")).build();
        var o = orchestrator(def);
        var id = o.start(def, "o-1", new Order("o-1", 0, false, "new"));

        for (int i = 0; i < 20 && view(o, id).status() != SagaStatus.COMPENSATED; i++) {
            runUntilIdle(o);
            clock.advance(Duration.ofSeconds(31));
        }

        assertThat(view(o, id).status()).isEqualTo(SagaStatus.COMPENSATED);
        // El paso que agoto los intentos pudo haber hecho su efecto: tambien se compensa, y primero.
        assertThat(calls).containsExactly("reserve", "charge", "undo-always-down", "refund", "release");
    }

    @Test
    void run_whenFailureAfterThePivot_thenRetriesUntilFailedAndResumeFinishesWithoutCompensating() {
        var healthy = new AtomicInteger(0);
        var def = SagaDefinition.named("p", Order.class)
                .step("reserve", c -> {
                    calls.add("reserve");
                    return c.data();
                }, c -> calls.add("release"))
                .pivot("charge", c -> {
                    calls.add("charge");
                    return c.data();
                })
                .retryable("notify", c -> {
                    calls.add("notify");
                    if (healthy.get() == 0) {
                        throw new IllegalStateException("correo caido");
                    }
                    return c.data();
                }).build();
        var o = orchestrator(def);
        var id = o.start(def, "o-1", new Order("o-1", 0, false, "new"));

        for (int i = 0; i < 10 && view(o, id).status() != SagaStatus.FAILED; i++) {
            runUntilIdle(o);
            clock.advance(Duration.ofSeconds(31));
        }
        assertThat(view(o, id).status()).isEqualTo(SagaStatus.FAILED);
        assertThat(o.stuck()).extracting(SagaView::id).containsExactly(id);
        assertThat(calls).doesNotContain("release");

        healthy.set(1);
        o.resume(id);
        runUntilIdle(o);

        assertThat(view(o, id).status()).isEqualTo(SagaStatus.COMPLETED);
        assertThat(o.stuck()).isEmpty();
    }

    @Test
    void run_whenBusinessFailureAtThePivot_thenCompensatesThePreviousSteps() {
        var def = SagaDefinition.named("p2", Order.class)
                .step("reserve", c -> c.data(), c -> calls.add("release"))
                .pivot("charge", c -> {
                    throw new SagaStepFailedException("tarjeta rechazada");
                })
                .retryable("notify", c -> c.data()).build();
        var o = orchestrator(def);
        var id = o.start(def, "o-1", new Order("o-1", 0, false, "new"));

        runUntilIdle(o);

        assertThat(view(o, id).status()).isEqualTo(SagaStatus.COMPENSATED);
        assertThat(calls).containsExactly("release");
    }

    @Test
    void run_whenACompensationFailsOnce_thenItIsRetriedAndFinishes() {
        var failOnce = new AtomicInteger(1);
        var def = SagaDefinition.named("c", Order.class)
                .step("reserve", c -> c.data(), c -> {
                    calls.add("release");
                    if (failOnce.getAndDecrement() > 0) {
                        throw new IllegalStateException("inventario no responde");
                    }
                })
                .step("charge", c -> {
                    throw new SagaStepFailedException("rechazada");
                }, c -> calls.add("refund")).build();
        var o = orchestrator(def);
        var id = o.start(def, "o-1", new Order("o-1", 0, false, "new"));

        runUntilIdle(o);
        assertThat(view(o, id).status()).isEqualTo(SagaStatus.COMPENSATING);
        clock.advance(Duration.ofSeconds(2));
        runUntilIdle(o);

        assertThat(view(o, id).status()).isEqualTo(SagaStatus.COMPENSATED);
        assertThat(calls).containsExactly("release", "release");
    }

    @Test
    void run_whenACompensationExhaustsItsAttempts_thenFailed() {
        var def = SagaDefinition.named("c2", Order.class)
                .step("reserve", c -> c.data(), c -> {
                    throw new IllegalStateException("inventario caido");
                })
                .step("charge", c -> {
                    throw new SagaStepFailedException("rechazada");
                }, c -> { }).build();
        var o = orchestrator(def);
        var id = o.start(def, "o-1", new Order("o-1", 0, false, "new"));

        for (int i = 0; i < 10 && view(o, id).status() != SagaStatus.FAILED; i++) {
            runUntilIdle(o);
            clock.advance(Duration.ofSeconds(31));
        }

        assertThat(view(o, id).status()).isEqualTo(SagaStatus.FAILED);
    }

    private SagaDefinition<Order> withPayment() {
        return SagaDefinition.named("pay", Order.class)
                .step("reserve", c -> c.data().with(1, false, "reserved"), c -> calls.add("release"))
                .awaits("payment-confirmed", Duration.ofMinutes(10), null)
                .pivot("noop", c -> c.data()).build();
    }

    @Test
    void awaits_whenSignalArrives_thenAdvancesWithTheUpdatedData() {
        var def = SagaDefinition.named("pay", Order.class)
                .step("reserve", c -> c.data().with(1, false, "reserved"), c -> calls.add("release"))
                .awaits("payment-confirmed", Duration.ofMinutes(10), null)
                .pivot("ship", c -> c.data()).build();
        var o = orchestrator(def);
        var id = o.start(def, "o-1", new Order("o-1", 0, false, "new"));

        runUntilIdle(o);
        assertThat(view(o, id).status()).isEqualTo(SagaStatus.WAITING);

        UnaryOperator<Order> paid = order -> order.with(order.reserved(), true, "paid");
        assertThat(o.signal(id, "payment-confirmed", paid)).isTrue();
        runUntilIdle(o);

        assertThat(view(o, id).status()).isEqualTo(SagaStatus.COMPLETED);
        assertThat(o.data(def, id).paid()).isTrue();
        assertThat(o.signal(id, "payment-confirmed", paid)).as("senal duplicada").isFalse();
    }

    @Test
    void awaits_whenSignalArrivesBeforeTheSagaIsWaiting_thenItIsNotLost() {
        var def = withPayment();
        var o = orchestrator(def);
        var id = o.start(def, "o-1", new Order("o-1", 0, false, "new"));

        o.runDue();
        assertThat(view(o, id).status()).isEqualTo(SagaStatus.RUNNING);
        UnaryOperator<Order> paid = order -> order.with(order.reserved(), true, "paid");
        assertThat(o.signal(id, "payment-confirmed", paid)).as("senal temprana").isTrue();
        runUntilIdle(o);

        assertThat(view(o, id).status()).isEqualTo(SagaStatus.COMPLETED);
        assertThat(o.data(def, id).paid()).isTrue();
        assertThat(calls).doesNotContain("release");
    }

    private SagaDefinition<Order> twoStepsBeforePayment() {
        return SagaDefinition.named("pay2", Order.class)
                .step("reserve", c -> c.data().with(1, c.data().paid(), "reserved"), c -> calls.add("release"))
                .step("charge", c -> c.data(), c -> calls.add("refund"))
                .awaits("payment-confirmed", Duration.ofMinutes(10), null)
                .pivot("ship", c -> c.data()).build();
    }

    @Test
    void awaits_whenSignalArrivesTwoStepsEarly_thenTheSagaCrossesTheWaitWithoutWaiting() {
        var def = twoStepsBeforePayment();
        var o = orchestrator(def);
        var id = o.start(def, "o-1", new Order("o-1", 0, false, "new"));

        UnaryOperator<Order> paid = order -> order.with(order.reserved(), true, "paid");
        assertThat(o.signal(id, "payment-confirmed", paid)).as("senal antes de llegar al paso").isTrue();
        runUntilIdle(o);

        assertThat(view(o, id).status()).isEqualTo(SagaStatus.COMPLETED);
        assertThat(o.data(def, id).paid()).isTrue();
        assertThat(o.history(id)).extracting(SagaLogEntry::outcome).doesNotContain("WAITING");
        assertThat(calls).doesNotContain("release", "refund");
    }

    @Test
    void awaits_whenTheEarlySignalIsRepeated_thenOnlyTheFirstCounts() {
        var def = twoStepsBeforePayment();
        var o = orchestrator(def);
        var id = o.start(def, "o-1", new Order("o-1", 0, false, "new"));
        UnaryOperator<Order> paid = order -> order.with(order.reserved(), true, "paid");

        assertThat(o.signal(id, "payment-confirmed", paid)).isTrue();
        assertThat(o.signal(id, "payment-confirmed", paid)).isFalse();
    }

    @Test
    void awaits_whenEarlySignalIsForAStepThatDoesNotWaitOrDoesNotExist_thenItIsRejected() {
        var def = twoStepsBeforePayment();
        var o = orchestrator(def);
        var id = o.start(def, "o-1", new Order("o-1", 0, false, "new"));
        UnaryOperator<Order> same = UnaryOperator.identity();

        assertThat(o.signal(id, "ship", same)).as("paso que no espera").isFalse();
        assertThat(o.signal(id, "inexistente", same)).isFalse();
    }

    @Test
    void awaits_whenAnEarlySignalWasAcceptedButAPreviousStepFailsForBusiness_thenTheSagaCompensates() {
        var def = SagaDefinition.named("pay3", Order.class)
                .step("reserve", c -> c.data().with(1, false, "reserved"), c -> calls.add("release"))
                .step("charge", c -> { throw new SagaStepFailedException("sin fondos"); }, c -> calls.add("refund"))
                .awaits("payment-confirmed", Duration.ofMinutes(10), null)
                .pivot("ship", c -> c.data()).build();
        var o = orchestrator(def);
        var id = o.start(def, "o-1", new Order("o-1", 0, false, "new"));

        assertThat(o.signal(id, "payment-confirmed", UnaryOperator.<Order>identity())).isTrue();
        runUntilIdle(o);

        assertThat(view(o, id).status()).isEqualTo(SagaStatus.COMPENSATED);
        assertThat(calls).containsExactly("release");
    }

    private SagaDefinition<Order> payWithCompensation() {
        return SagaDefinition.named("pay-c", Order.class)
                .step("reserve", c -> c.data().with(1, false, "reserved"), c -> calls.add("release"))
                .awaits("payment-confirmed", Duration.ofMinutes(10), c -> calls.add("cancel-payment"))
                .pivot("ship", c -> c.data()).build();
    }

    @Test
    void cancel_whenWaiting_thenCompensatesFromTheAwaitingStepIncluded() {
        var def = payWithCompensation();
        var o = orchestrator(def);
        var id = o.start(def, "o-1", new Order("o-1", 0, false, "new"));
        runUntilIdle(o);
        assertThat(view(o, id).status()).isEqualTo(SagaStatus.WAITING);

        assertThat(o.cancel(id)).isTrue();
        runUntilIdle(o);

        assertThat(view(o, id).status()).isEqualTo(SagaStatus.COMPENSATED);
        assertThat(calls).containsExactly("cancel-payment", "release");
        assertThat(o.history(id)).extracting(SagaLogEntry::kind).contains("CANCEL");
        assertThat(o.cancel(id)).as("ya terminada").isFalse();
        assertThat(o.signal(id, "payment-confirmed", UnaryOperator.<Order>identity())).isFalse();
    }

    @Test
    void cancel_whenRunningAndNothingExecutedYet_thenEndsCompensatedWithoutCalls() {
        var def = payWithCompensation();
        var o = orchestrator(def);
        var id = o.start(def, "o-1", new Order("o-1", 0, false, "new"));

        assertThat(o.cancel(id)).isTrue();
        runUntilIdle(o);

        assertThat(view(o, id).status()).isEqualTo(SagaStatus.COMPENSATED);
        assertThat(calls).isEmpty();
    }

    @Test
    void cancel_whenTheSagaPassedThePivot_thenItIsRejected() {
        var def = SagaDefinition.named("after-pivot", Order.class)
                .pivot("confirm", c -> c.data())
                .retryable("notify", c -> { throw new IllegalStateException("el correo no responde"); })
                .build();
        var o = orchestrator(def);
        var id = o.start(def, "o-1", new Order("o-1", 0, false, "new"));
        runUntilIdle(o);
        assertThat(view(o, id).status()).isEqualTo(SagaStatus.RUNNING);

        assertThat(o.cancel(id)).isFalse();
        assertThat(view(o, id).status()).isEqualTo(SagaStatus.RUNNING);
    }

    @Test
    void cancel_whenTheSagaDoesNotExist_thenFalse() {
        assertThat(orchestrator(payWithCompensation()).cancel(UUID.randomUUID())).isFalse();
    }

    @Test
    void countByStatus_whenSagasInDifferentStates_thenCountsEachOne() {
        var done = SagaDefinition.named("done", Order.class).pivot("p", c -> c.data()).build();
        var def = payWithCompensation();
        var o = orchestrator(done, def);
        o.start(done, "a", new Order("a", 0, false, "n"));
        o.start(def, "b", new Order("b", 0, false, "n"));
        runUntilIdle(o);

        var counts = o.countByStatus();

        assertThat(counts).containsEntry(SagaStatus.COMPLETED, 1L).containsEntry(SagaStatus.WAITING, 1L)
                .containsEntry(SagaStatus.FAILED, 0L);
    }

    @Test
    void purge_whenFinishedSagasAreOlderThanTheRetention_thenDeletesThemWithTheirLogAndKeepsTheRest() {
        var done = SagaDefinition.named("done", Order.class).pivot("p", c -> c.data()).build();
        var def = payWithCompensation();
        var o = orchestrator(done, def);
        var finished = o.start(done, "a", new Order("a", 0, false, "n"));
        var waiting = o.start(def, "b", new Order("b", 0, false, "n"));
        runUntilIdle(o);

        assertThat(o.purge(Duration.ofDays(30), 100)).as("todavia reciente").isZero();
        clock.advance(Duration.ofDays(40));

        assertThat(o.purge(Duration.ofDays(30), 100)).isEqualTo(1);
        assertThat(o.find(finished)).isEmpty();
        assertThat(o.history(finished)).isEmpty();
        assertThat(o.find(waiting)).as("una saga en curso nunca se borra").isPresent();
    }

    @Test
    void purge_whenThereAreMoreThanTheBatch_thenDeletesOnlyTheBatch() {
        var done = SagaDefinition.named("done", Order.class).pivot("p", c -> c.data()).build();
        var o = orchestrator(done);
        for (int i = 0; i < 3; i++) {
            o.start(done, "k" + i, new Order("k" + i, 0, false, "n"));
        }
        runUntilIdle(o);
        clock.advance(Duration.ofDays(40));

        assertThat(o.purge(Duration.ofDays(30), 2)).isEqualTo(2);
        assertThat(o.purge(Duration.ofDays(30), 2)).isEqualTo(1);
    }

    @Test
    void observer_whenStepsRunAndRetry_thenReportsEachExecution() {
        var attempts = new java.util.concurrent.atomic.AtomicInteger();
        var def = SagaDefinition.named("obs", Order.class)
                .step("flaky", c -> {
                    if (attempts.getAndIncrement() == 0) {
                        throw new IllegalStateException("cae una vez");
                    }
                    return c.data();
                }, c -> calls.add("undo"))
                .pivot("done", c -> c.data()).build();
        var o = observedOrchestrator(def);
        o.start(def, "o-1", new Order("o-1", 0, false, "n"));

        runUntilIdle(o);
        clock.advance(Duration.ofSeconds(5));
        runUntilIdle(o);

        assertThat(observed).containsSubsequence("obs/flaky/EXECUTE/RETRY", "obs/flaky/EXECUTE/OK", "obs/done/EXECUTE/OK");
    }

    @Test
    void awaits_whenTheTimeoutExpires_thenCompensatesAndALateSignalIsIgnored() {
        var def = withPayment();
        var o = orchestrator(def);
        var id = o.start(def, "o-1", new Order("o-1", 0, false, "new"));
        runUntilIdle(o);
        assertThat(view(o, id).status()).isEqualTo(SagaStatus.WAITING);

        clock.advance(Duration.ofMinutes(11));
        runUntilIdle(o);

        assertThat(view(o, id).status()).isEqualTo(SagaStatus.COMPENSATED);
        assertThat(calls).containsExactly("release");
        assertThat(o.signal(id, "payment-confirmed", UnaryOperator.<Order>identity())).isFalse();
        assertThat(o.history(id)).extracting(SagaLogEntry::kind).contains("TIMEOUT");
    }

    @Test
    void start_whenSameBusinessKey_thenReturnsTheSameSagaAndRunsItOnce() {
        var def = checkout().build();
        var o = orchestrator(def);

        var first = o.start(def, "o-1", new Order("o-1", 0, false, "new"));
        var second = o.start(def, "o-1", new Order("o-1", 99, false, "otro"));
        runUntilIdle(o);

        assertThat(second).isEqualTo(first);
        assertThat(calls).containsExactly("reserve", "charge");
    }

    @Test
    void runDue_whenTwoOrchestratorsRace_thenEachStepRunsOnce() throws Exception {
        var def = checkout().build();
        var a = orchestrator(def);
        var b = orchestrator(def);
        int sagas = 20;
        for (int i = 0; i < sagas; i++) {
            a.start(def, "o-" + i, new Order("o-" + i, 0, false, "new"));
        }
        var barrier = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var fa = pool.submit(() -> {
                barrier.await(10, TimeUnit.SECONDS);
                runUntilIdle(a);
                return null;
            });
            var fb = pool.submit(() -> {
                barrier.await(10, TimeUnit.SECONDS);
                runUntilIdle(b);
                return null;
            });
            fa.get(30, TimeUnit.SECONDS);
            fb.get(30, TimeUnit.SECONDS);
        }

        assertThat(jdbc.queryForObject("select count(*) from saga_instances where status = 'COMPLETED'", Integer.class))
                .isEqualTo(sagas);
        assertThat(calls.stream().filter("reserve"::equals).count()).isEqualTo(sagas);
        assertThat(calls.stream().filter("charge"::equals).count()).isEqualTo(sagas);
    }

    @Test
    void runDue_whenAWorkerDiesAndItsLeaseExpires_thenAnotherResumesAndTheStaleResultIsDiscarded() throws Exception {
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var executions = new AtomicInteger();
        var def = SagaDefinition.named("lease", Order.class).step("slow", c -> {
            int n = executions.incrementAndGet();
            if (n == 1) {
                started.countDown();
                try {
                    release.await(20, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return c.data().with(0, false, "stale");
            }
            return c.data().with(0, false, "fresh");
        }, c -> { }).build();
        var dying = orchestrator(def);
        var other = orchestrator(def);
        var id = dying.start(def, "o-1", new Order("o-1", 0, false, "new"));
        try (var pool = Executors.newSingleThreadExecutor()) {
            var stale = pool.submit(() -> dying.runDue());
            assertThat(started.await(10, TimeUnit.SECONDS)).isTrue();

            clock.advance(Duration.ofSeconds(31));
            runUntilIdle(other);
            assertThat(view(other, id).status()).isEqualTo(SagaStatus.COMPLETED);

            release.countDown();
            stale.get(20, TimeUnit.SECONDS);
        }

        assertThat(executions).hasValue(2);
        assertThat(other.data(def, id).note()).isEqualTo("fresh");
        assertThat(view(other, id).status()).isEqualTo(SagaStatus.COMPLETED);
    }

    @Test
    void awaits_whenTheTimeoutExpires_thenTheWaitingStepIsCompensatedToo() {
        var def = payWithCompensation();
        var o = orchestrator(def);
        var id = o.start(def, "o-1", new Order("o-1", 0, false, "new"));
        runUntilIdle(o);

        clock.advance(Duration.ofMinutes(11));
        runUntilIdle(o);

        assertThat(view(o, id).status()).isEqualTo(SagaStatus.COMPENSATED);
        assertThat(calls).containsExactly("cancel-payment", "release");
    }

    @Test
    void cancel_whenAStepIsBeingRetried_thenItIsCompensatedToo() {
        var def = checkout().step("flaky", c -> {
            throw new IllegalStateException("timeout");
        }, c -> calls.add("undo-flaky")).build();
        var o = orchestrator(def);
        var id = o.start(def, "o-1", new Order("o-1", 0, false, "new"));
        runUntilIdle(o);

        assertThat(o.cancel(id)).isTrue();
        runUntilIdle(o);

        assertThat(calls).containsExactly("reserve", "charge", "undo-flaky", "refund", "release");
    }

    private void createOutboxAndEffects() throws Exception {
        var sql = new String(SagaIntegrationTest.class.getResourceAsStream("/db/outbox/outbox_events.sql").readAllBytes());
        tx().executeWithoutResult(s -> {
            jdbc.execute(sql);
            jdbc.execute("CREATE TABLE IF NOT EXISTS effects (name TEXT NOT NULL)");
            jdbc.execute("DELETE FROM effects");
            jdbc.execute("DELETE FROM outbox_events");
        });
    }

    private TransactionTemplate tx() {
        return new TransactionTemplate(new DataSourceTransactionManager(dataSource));
    }

    private List<String> effects() {
        return tx().execute(s -> jdbc.queryForList("SELECT name FROM effects ORDER BY name", String.class));
    }

    private List<String> events() {
        return tx().execute(s -> jdbc.queryForList("SELECT event_type FROM outbox_events ORDER BY event_type", String.class));
    }

    private void publish(String type) {
        new OutboxRecorder(jdbc, "outbox_events", () -> null, clock)
                .record(new OutboxMessage(UUID.randomUUID(), "orders", "o-1", type, "{}", Map.of(), null));
        jdbc.update("INSERT INTO effects (name) VALUES (?)", type);
    }

    @Test
    void onCommit_whenStepsAndCompensationsSucceed_thenEventsAreSavedWithTheSagaState() throws Exception {
        createOutboxAndEffects();
        var def = SagaDefinition.named("evt", Order.class)
                .step("reserve", c -> {
                    c.onCommit(() -> publish("reserved"));
                    return c.data();
                }, c -> c.onCommit(() -> publish("released")))
                .step("charge", c -> {
                    c.onCommit(() -> publish("never"));
                    throw new SagaStepFailedException("rechazada");
                }, c -> { }).build();
        var o = orchestrator(def);
        var id = o.start(def, "o-1", new Order("o-1", 0, false, "new"));

        runUntilIdle(o);

        assertThat(view(o, id).status()).isEqualTo(SagaStatus.COMPENSATED);
        assertThat(events()).containsExactly("released", "reserved");
    }

    @Test
    void onCommit_whenItFails_thenNothingIsSavedAndTheStepIsRetried() throws Exception {
        createOutboxAndEffects();
        var failOnce = new AtomicInteger(1);
        var def = SagaDefinition.named("evt2", Order.class)
                .step("reserve", c -> {
                    c.onCommit(() -> {
                        publish("reserved");
                        if (failOnce.getAndDecrement() > 0) {
                            throw new IllegalStateException("base ocupada");
                        }
                    });
                    return c.data();
                }, c -> { }).build();
        var o = orchestrator(def);
        var id = o.start(def, "o-1", new Order("o-1", 0, false, "new"));

        runUntilIdle(o);
        assertThat(view(o, id).status()).isEqualTo(SagaStatus.RUNNING);
        assertThat(events()).isEmpty();

        clock.advance(Duration.ofSeconds(2));
        runUntilIdle(o);

        assertThat(view(o, id).status()).isEqualTo(SagaStatus.COMPLETED);
        assertThat(events()).containsExactly("reserved");
        assertThat(effects()).containsExactly("reserved");
    }

    @Test
    void onCommit_whenAnotherWorkerTookTheSagaOver_thenTheStaleEventIsNotSaved() throws Exception {
        createOutboxAndEffects();
        var def = SagaDefinition.named("evt3", Order.class)
                .step("reserve", c -> {
                    tx().executeWithoutResult(s -> jdbc.update("UPDATE saga_instances SET version = version + 1"));
                    c.onCommit(() -> publish("stale"));
                    return c.data();
                }, c -> { }).build();
        var o = orchestrator(def);
        o.start(def, "o-1", new Order("o-1", 0, false, "new"));

        o.runDue();

        assertThat(events()).isEmpty();
    }
}
