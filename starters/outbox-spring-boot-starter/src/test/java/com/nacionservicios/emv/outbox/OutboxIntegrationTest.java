package com.nacionservicios.emv.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.zaxxer.hikari.HikariDataSource;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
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

@Testcontainers
class OutboxIntegrationTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(DockerImageName.parse("postgres:16-alpine"));

    private static HikariDataSource dataSource;
    private static JdbcTemplate jdbc;
    private static TransactionTemplate tx;

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-13T10:00:00Z"));
    private final OutboxProperties props = new OutboxProperties(true, "outbox_events", Duration.ofMillis(100), 10, 3,
            Duration.ofSeconds(1), Duration.ofSeconds(30), Duration.ofDays(7));
    private final ConcurrentLinkedQueue<OutboxMessage> delivered = new ConcurrentLinkedQueue<>();
    private OutboxRecorder recorder;

    @BeforeAll
    static void createPool() throws Exception {
        dataSource = new HikariDataSource();
        dataSource.setJdbcUrl(POSTGRES.getJdbcUrl());
        dataSource.setUsername(POSTGRES.getUsername());
        dataSource.setPassword(POSTGRES.getPassword());
        dataSource.setMaximumPoolSize(8);
        jdbc = new JdbcTemplate(dataSource);
        tx = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        try (var in = OutboxIntegrationTest.class.getResourceAsStream("/db/outbox/outbox_events.sql")) {
            jdbc.execute(new String(in.readAllBytes()));
        }
    }

    @AfterAll
    static void closePool() {
        dataSource.close();
    }

    @BeforeEach
    void clean() {
        jdbc.execute("TRUNCATE outbox_events");
        delivered.clear();
        recorder = new OutboxRecorder(jdbc, "outbox_events", () -> "00-trace-span-01", clock);
    }

    private OutboxRelay relay(OutboxSink sink) {
        return new OutboxRelay(jdbc, tx, sink, props, clock);
    }

    private OutboxMessage message(String key) {
        return OutboxMessage.of("orders.placed.v1", key, "com.eshop.order.placed.v1", "{\"orderId\":\"" + key + "\"}")
                .withHeader("tenant", "swn");
    }

    private String status(OutboxMessage m) {
        return jdbc.queryForObject("select status from outbox_events where id = ?", String.class, m.id());
    }

    @Test
    void record_whenRunnerIsWaiting_thenDeliversWithoutWaitingForThePollInterval() throws Exception {
        var arrived = new java.util.concurrent.Semaphore(0);
        var runner = new OutboxRelayRunner(relay(m -> {
            delivered.add(m);
            arrived.release();
        }), Duration.ofHours(1));
        runner.start();
        try {
            var waking = new OutboxRecorder(jdbc, "outbox_events", () -> null, clock, runner::wake);

            tx.executeWithoutResult(s -> waking.record(message("k1")));

            assertThat(arrived.tryAcquire(5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
        } finally {
            runner.stop();
        }
    }

    @Test
    void record_whenNoTransaction_thenFails() {
        assertThatThrownBy(() -> recorder.record(message("k1"))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void relay_whenTransactionCommits_thenDeliversOnceWithHeadersAndTraceparentAndMarksSent() {
        var m = message("k1");
        tx.executeWithoutResult(s -> recorder.record(m));

        var relay = relay(delivered::add);
        assertThat(relay.poll()).isEqualTo(1);
        assertThat(relay.poll()).isZero();

        assertThat(delivered).hasSize(1);
        var sent = delivered.peek();
        assertThat(sent.id()).isEqualTo(m.id());
        assertThat(sent.key()).isEqualTo("k1");
        assertThat(sent.headers()).containsEntry("tenant", "swn");
        assertThat(sent.traceparent()).isEqualTo("00-trace-span-01");
        assertThat(status(m)).isEqualTo("SENT");
    }

    @Test
    void relay_whenTransactionRollsBack_thenNothingIsDelivered() {
        tx.executeWithoutResult(s -> {
            recorder.record(message("k1"));
            s.setRollbackOnly();
        });

        assertThat(relay(delivered::add).poll()).isZero();
        assertThat(delivered).isEmpty();
        assertThat(jdbc.queryForObject("select count(*) from outbox_events", Integer.class)).isZero();
    }

    @Test
    void relay_whenSinkFails_thenRetriesAfterBackoffAndEventuallyDelivers() {
        var m = message("k1");
        tx.executeWithoutResult(s -> recorder.record(m));
        var calls = new AtomicInteger();
        var relay = relay(msg -> {
            if (calls.incrementAndGet() == 1) {
                throw new IllegalStateException("broker caido");
            }
            delivered.add(msg);
        });

        assertThat(relay.poll()).isZero();
        assertThat(status(m)).isEqualTo("PENDING");
        assertThat(relay.poll()).as("aun en backoff").isZero();

        clock.advance(Duration.ofSeconds(2));
        assertThat(relay.poll()).isEqualTo(1);
        assertThat(status(m)).isEqualTo("SENT");
        assertThat(delivered).hasSize(1);
    }

    @Test
    void relay_whenTheBrokerFailsInTheMiddleOfABatch_thenStopsTheBatchAndLeavesTheRestUntouched() {
        for (int i = 0; i < 3; i++) {
            var m = message("k" + i);
            tx.executeWithoutResult(s -> recorder.record(m));
            clock.advance(Duration.ofMillis(1));
        }
        var calls = new AtomicInteger();
        var relay = relay(msg -> {
            calls.incrementAndGet();
            throw new IllegalStateException("broker caido");
        });

        relay.poll();

        assertThat(calls).hasValue(1);
        assertThat(jdbc.queryForObject("select count(*) from outbox_events where attempts = 0", Integer.class)).isEqualTo(2);
    }

    @Test
    void relay_whenAttemptsExhausted_thenMarksFailedAndKeepsLastError() {
        var m = message("k1");
        tx.executeWithoutResult(s -> recorder.record(m));
        var relay = relay(msg -> {
            throw new IllegalStateException("siempre falla");
        });

        for (int i = 0; i < 3; i++) {
            relay.poll();
            clock.advance(Duration.ofMinutes(1));
        }

        assertThat(status(m)).isEqualTo("FAILED");
        assertThat(jdbc.queryForObject("select last_error from outbox_events where id = ?", String.class, m.id()))
                .contains("siempre falla");
        assertThat(relay.poll()).isZero();
    }

    @Test
    void relay_whenTwoInstancesPollConcurrently_thenEachMessageIsDeliveredOnce() throws Exception {
        int total = 40;
        for (int i = 0; i < total; i++) {
            var m = message("k" + i);
            tx.executeWithoutResult(s -> recorder.record(m));
        }
        var slow = (OutboxSink) msg -> {
            Thread.sleep(5);
            delivered.add(msg);
        };
        var smallBatch = new OutboxProperties(true, "outbox_events", Duration.ofMillis(100), 5, 3,
                Duration.ofSeconds(1), Duration.ofSeconds(30), Duration.ofDays(7));
        var a = new OutboxRelay(jdbc, tx, slow, smallBatch, clock);
        var b = new OutboxRelay(jdbc, tx, slow, smallBatch, clock);
        var barrier = new CyclicBarrier(2);
        var pool = Executors.newFixedThreadPool(2);
        try {
            for (var relay : List.of(a, b)) {
                pool.submit(() -> {
                    barrier.await();
                    while (relay.poll() > 0) {
                        // sigue hasta vaciar
                    }
                    return null;
                });
            }
        } finally {
            pool.shutdown();
            assertThat(pool.awaitTermination(60, TimeUnit.SECONDS)).isTrue();
        }

        assertThat(delivered).hasSize(total);
        assertThat(delivered.stream().map(OutboxMessage::id).distinct().count()).isEqualTo(total);
    }

    @Test
    void cleanup_whenSentOlderThanRetention_thenDeletesOnlySent() {
        var sentOld = message("old");
        var pending = message("pend");
        tx.executeWithoutResult(s -> recorder.record(sentOld));
        relay(delivered::add).poll();
        tx.executeWithoutResult(s -> recorder.record(pending));
        clock.advance(Duration.ofDays(8));

        var deleted = relay(delivered::add).cleanup();

        assertThat(deleted).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from outbox_events where id = ?", Integer.class, pending.id())).isEqualTo(1);
    }

    static final class MutableClock extends Clock {
        private Instant now;

        MutableClock(Instant start) {
            this.now = start;
        }

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
