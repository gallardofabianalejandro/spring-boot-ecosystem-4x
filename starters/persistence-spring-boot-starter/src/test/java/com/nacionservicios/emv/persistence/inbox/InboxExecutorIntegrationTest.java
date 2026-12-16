package com.nacionservicios.emv.persistence.inbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nacionservicios.emv.persistence.inbox.InboxExecutor.EventKey;
import com.zaxxer.hikari.HikariDataSource;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/** El Inbox contra PostgreSQL real: marca y efecto en la misma transaccion, con replicas compitiendo por el mismo evento. */
@Testcontainers
class InboxExecutorIntegrationTest {

    private static final int REPLICAS = 8;

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(DockerImageName.parse("postgres:16-alpine"));

    private static HikariDataSource dataSource;

    private JdbcTemplate jdbc;
    private InboxExecutor inbox;

    @BeforeAll
    static void createPool() {
        dataSource = new HikariDataSource();
        dataSource.setJdbcUrl(POSTGRES.getJdbcUrl());
        dataSource.setUsername(POSTGRES.getUsername());
        dataSource.setPassword(POSTGRES.getPassword());
        dataSource.setMaximumPoolSize(REPLICAS + 2);
        new JdbcTemplate(dataSource).execute("""
                CREATE TABLE IF NOT EXISTS inbox (
                    consumer    VARCHAR(100) NOT NULL,
                    source      VARCHAR(100) NOT NULL,
                    event_id    VARCHAR(255) NOT NULL,
                    received_at TIMESTAMP    NOT NULL DEFAULT now(),
                    PRIMARY KEY (consumer, source, event_id)
                )""");
        new JdbcTemplate(dataSource).execute("CREATE TABLE IF NOT EXISTS effect_log (event_id VARCHAR(255))");
    }

    @AfterAll
    static void closePool() {
        dataSource.close();
    }

    @BeforeEach
    void cleanAndBuild() {
        jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("TRUNCATE inbox");
        jdbc.execute("TRUNCATE effect_log");
        inbox = new InboxExecutor(jdbc, new DataSourceTransactionManager(dataSource), "inbox");
    }

    @Test
    void process_whenFirstDelivery_thenRunsTheEffectAndRecordsTheKey() {
        var runs = new AtomicInteger();

        var processed = inbox.process(new EventKey("cart.clear", "orders", "e-1"), runs::incrementAndGet);

        assertThat(processed).isTrue();
        assertThat(runs).hasValue(1);
        assertThat(count("inbox")).isEqualTo(1);
    }

    @Test
    void process_whenSameEventDeliveredTwice_thenTheEffectRunsOnce() {
        var runs = new AtomicInteger();
        var key = new EventKey("cart.clear", "orders", "e-1");

        inbox.process(key, runs::incrementAndGet);
        var second = inbox.process(key, runs::incrementAndGet);

        assertThat(second).isFalse();
        assertThat(runs).hasValue(1);
    }

    @Test
    void process_whenTheEffectThrows_thenNoMarkRemainsAndRedeliveryAppliesIt() {
        var key = new EventKey("cart.clear", "orders", "e-1");
        var runs = new AtomicInteger();

        assertThatThrownBy(() -> inbox.process(key, () -> {
            throw new IllegalStateException("boom");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(count("inbox")).isZero();

        assertThat(inbox.process(key, runs::incrementAndGet)).isTrue();
        assertThat(runs).hasValue(1);
    }

    @Test
    void process_whenTheEffectWritesAndThenThrows_thenTheWriteIsRolledBackWithTheMark() {
        var key = new EventKey("cart.clear", "orders", "e-1");

        assertThatThrownBy(() -> inbox.process(key, () -> {
            jdbc.update("INSERT INTO effect_log VALUES ('e-1')");
            throw new IllegalStateException("boom");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(count("effect_log")).isZero();
        assertThat(count("inbox")).isZero();
    }

    @Test
    void process_whenTheEffectWritesAndSucceeds_thenWriteAndMarkAreCommittedTogether() {
        inbox.process(new EventKey("cart.clear", "orders", "e-1"),
                () -> jdbc.update("INSERT INTO effect_log VALUES ('e-1')"));

        assertThat(count("effect_log")).isEqualTo(1);
        assertThat(count("inbox")).isEqualTo(1);
    }

    @Test
    void process_whenTwoConsumersReceiveTheSameEvent_thenEachAppliesItOnce() {
        var runs = new AtomicInteger();

        var a = inbox.process(new EventKey("cart.clear", "orders", "e-1"), runs::incrementAndGet);
        var b = inbox.process(new EventKey("order.audit", "orders", "e-1"), runs::incrementAndGet);

        assertThat(a).isTrue();
        assertThat(b).isTrue();
        assertThat(runs).hasValue(2);
    }

    @Test
    void process_whenReplicasRaceForTheSameEvent_thenTheEffectRunsExactlyOnce() throws Exception {
        var runs = new AtomicInteger();
        var key = new EventKey("cart.clear", "orders", "e-race");
        var barrier = new CyclicBarrier(REPLICAS);
        var pool = Executors.newFixedThreadPool(REPLICAS);
        try {
            List<Future<Boolean>> results = IntStream.range(0, REPLICAS).mapToObj(i -> pool.submit(() -> {
                barrier.await();
                return inbox.process(key, runs::incrementAndGet);
            })).toList();
            var winners = 0;
            for (var f : results) {
                if (f.get(30, TimeUnit.SECONDS)) {
                    winners++;
                }
            }
            assertThat(winners).isEqualTo(1);
            assertThat(runs).hasValue(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void purgeOlderThan_whenMarksAreOld_thenOnlyTheOldOnesAreRemoved() {
        jdbc.update("INSERT INTO inbox(consumer, source, event_id, received_at) VALUES ('c','s','old', now() - interval '40 days')");
        jdbc.update("INSERT INTO inbox(consumer, source, event_id) VALUES ('c','s','new')");

        var removed = inbox.purgeOlderThan(Duration.ofDays(30));

        assertThat(removed).isEqualTo(1);
        assertThat(count("inbox")).isEqualTo(1);
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }
}
