package com.nacionservicios.emv.jobs;

import static org.assertj.core.api.Assertions.assertThat;

import com.zaxxer.hikari.HikariDataSource;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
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
class JobsIntegrationTest {

    static final class MutableClock extends Clock {
        private volatile Instant now = Instant.parse("2026-12-17T12:00:00Z");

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
    private final List<String> handled = Collections.synchronizedList(new ArrayList<>());
    private final JobProperties props = new JobProperties(true, Duration.ofMillis(200), 10, Duration.ofSeconds(30), 3,
            Duration.ofSeconds(1), Duration.ofSeconds(30));

    @BeforeAll
    static void schema() throws Exception {
        dataSource = new HikariDataSource();
        dataSource.setJdbcUrl(POSTGRES.getJdbcUrl());
        dataSource.setUsername(POSTGRES.getUsername());
        dataSource.setPassword(POSTGRES.getPassword());
        dataSource.setMaximumPoolSize(16);
        dataSource.setAutoCommit(false);
        var sql = new String(JobsIntegrationTest.class.getResourceAsStream("/db/jobs/jobs_tables.sql").readAllBytes());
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
        new TransactionTemplate(new DataSourceTransactionManager(dataSource)).executeWithoutResult(s -> jdbc.execute("DELETE FROM jobs"));
        handled.clear();
    }

    private JobQueue queue(JobHandler... handlers) {
        return queue(props, handlers);
    }

    private JobQueue queue(JobProperties props, JobHandler... handlers) {
        return new JobQueue(jdbc, new TransactionTemplate(new DataSourceTransactionManager(dataSource)), props, clock, List.of(handlers));
    }

    private static JobHandler handler(String type, java.util.function.Consumer<JobContext> body) {
        return new JobHandler() {
            public String type() {
                return type;
            }

            public void handle(JobContext context) {
                body.accept(context);
            }
        };
    }

    private void runUntilIdle(JobQueue q) {
        for (int i = 0; i < 50 && q.runDue() > 0; i++) {
            // sigue mientras haya trabajo vencido
        }
    }

    @Test
    void runDue_whenJobIsEnqueued_thenHandlerRunsOnceAndJobIsDone() {
        var q = queue(handler("mail", c -> handled.add(c.payload())));
        var id = q.enqueue("mail", null, "hola");

        runUntilIdle(q);

        assertThat(handled).containsExactly("hola");
        assertThat(q.find(id)).get().extracting(JobView::status).isEqualTo(JobStatus.DONE);
    }

    @Test
    void enqueue_whenSameDedupeKey_thenReturnsTheExistingJobAndItRunsOnce() {
        var q = queue(handler("mail", c -> handled.add(c.payload())));

        var first = q.enqueue("mail", "pedido-1", "a");
        var second = q.enqueue("mail", "pedido-1", "b");
        runUntilIdle(q);

        assertThat(second).isEqualTo(first);
        assertThat(handled).containsExactly("a");
    }

    @Test
    void runDue_whenHandlerFailsOnce_thenRetriesAfterBackoffAndSucceeds() {
        var calls = new AtomicInteger();
        var q = queue(handler("mail", c -> {
            if (calls.incrementAndGet() == 1) {
                throw new IllegalStateException("smtp caido");
            }
            handled.add("ok");
        }));
        var id = q.enqueue("mail", null, "x");

        runUntilIdle(q);
        assertThat(q.find(id)).get().extracting(JobView::status).isEqualTo(JobStatus.PENDING);
        assertThat(handled).isEmpty();

        clock.advance(Duration.ofSeconds(2));
        runUntilIdle(q);

        assertThat(handled).containsExactly("ok");
        assertThat(q.find(id)).get().extracting(JobView::status).isEqualTo(JobStatus.DONE);
    }

    @Test
    void runDue_whenAttemptsAreExhausted_thenFailsAndCanBeRetriedByAPerson() {
        var calls = new AtomicInteger();
        var q = queue(handler("mail", c -> {
            calls.incrementAndGet();
            throw new IllegalStateException("siempre falla");
        }));
        var id = q.enqueue("mail", null, "x");

        for (int i = 0; i < 5; i++) {
            runUntilIdle(q);
            clock.advance(Duration.ofMinutes(1));
        }

        assertThat(calls.get()).isEqualTo(3);
        assertThat(q.stuck()).extracting(JobView::id).containsExactly(id);
        assertThat(q.retry(id)).isTrue();
        assertThat(q.find(id)).get().extracting(JobView::status).isEqualTo(JobStatus.PENDING);
    }

    @Test
    void runDue_whenWorkerDiesHoldingTheLease_thenAnotherWorkerTakesOverAndTheLateResultIsDiscarded() {
        var q2 = queue(handler("mail", c -> handled.add("worker2")));
        var q1 = queue(handler("mail", c -> {
            handled.add("worker1");
            clock.advance(Duration.ofMinutes(5));
            q2.runDue();
        }));
        var id = q1.enqueue("mail", null, "x");

        q1.runDue();

        assertThat(handled).containsExactly("worker1", "worker2");
        assertThat(q1.find(id)).get().extracting(JobView::status).isEqualTo(JobStatus.DONE);
        assertThat(jdbc.queryForObject("SELECT attempts FROM jobs WHERE id = ?", Integer.class, id)).isEqualTo(1);
    }

    @Test
    void runDue_whenJobOutlivesItsLease_thenTheLeaseIsRenewedAndNobodyElseTakesIt() {
        var shortLease = new JobProperties(true, Duration.ofMillis(200), 10, Duration.ofMillis(300), 3,
                Duration.ofSeconds(1), Duration.ofSeconds(30));
        var other = queue(shortLease, handler("mail", c -> handled.add("worker2")));
        var q = queue(shortLease, handler("mail", c -> {
            handled.add("worker1");
            clock.advance(Duration.ofMillis(200));
            awaitLeaseBeyond(c.id(), clock.instant().plusMillis(200));
            clock.advance(Duration.ofMillis(200));
            other.runDue();
        }));
        q.enqueue("mail", null, "x");

        q.runDue();

        assertThat(handled).containsExactly("worker1");
    }

    private void awaitLeaseBeyond(java.util.UUID id, Instant instant) {
        var tx = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        long deadline = System.nanoTime() + Duration.ofSeconds(3).toNanos();
        while (System.nanoTime() < deadline) {
            var lockedUntil = tx.execute(s -> jdbc.queryForObject("SELECT locked_until FROM jobs WHERE id = ?",
                    java.sql.Timestamp.class, id));
            if (!lockedUntil.toInstant().isBefore(instant)) {
                return;
            }
            java.util.concurrent.locks.LockSupport.parkNanos(Duration.ofMillis(20).toNanos());
        }
    }

    @Test
    void runDue_whenBatchRunsLongerThanTheLease_thenNoJobRunsTwice() {
        var other = queue(handler("mail", c -> handled.add(c.payload())));
        var q = queue(handler("mail", c -> {
            handled.add(c.payload());
            clock.advance(Duration.ofSeconds(20));
            other.runDue();
        }));
        IntStream.range(0, 3).forEach(i -> q.enqueue("mail", null, "j" + i));

        runUntilIdle(q);

        assertThat(handled).containsExactlyInAnyOrder("j0", "j1", "j2");
    }

    @Test
    void runDue_whenManyWorkersRace_thenEveryJobIsHandledExactlyOnce() throws Exception {
        var q = queue(handler("mail", c -> handled.add(c.payload())));
        IntStream.range(0, 40).forEach(i -> q.enqueue("mail", null, "j" + i));

        try (var pool = Executors.newFixedThreadPool(8)) {
            var tasks = IntStream.range(0, 8).<Callable<Void>>mapToObj(i -> () -> {
                runUntilIdle(queue(handler("mail", c -> handled.add(c.payload()))));
                return null;
            }).toList();
            for (var f : pool.invokeAll(tasks)) {
                f.get();
            }
        }

        assertThat(handled).hasSize(40).doesNotHaveDuplicates();
    }

    @Test
    void enqueue_whenRunAtIsInTheFuture_thenWaitsUntilItsTime() {
        var q = queue(handler("mail", c -> handled.add("x")));
        q.enqueueAt("mail", null, "x", clock.instant().plusSeconds(60));

        runUntilIdle(q);
        assertThat(handled).isEmpty();

        clock.advance(Duration.ofSeconds(61));
        runUntilIdle(q);
        assertThat(handled).containsExactly("x");
    }

    @Test
    void runDue_whenThereIsNoHandlerForTheType_thenTheJobFailsWithAReadableError() {
        var q = queue(handler("mail", c -> { }));
        var id = q.enqueue("desconocido", null, "x");

        runUntilIdle(q);

        var view = q.find(id).orElseThrow();
        assertThat(view.status()).isEqualTo(JobStatus.FAILED);
        assertThat(view.lastError()).contains("desconocido");
    }
}
