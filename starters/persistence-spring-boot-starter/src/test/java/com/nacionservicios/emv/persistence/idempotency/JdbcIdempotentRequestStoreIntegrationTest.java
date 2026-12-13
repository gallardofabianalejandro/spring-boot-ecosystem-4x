package com.nacionservicios.emv.persistence.idempotency;

import static org.assertj.core.api.Assertions.assertThat;

import com.nacionservicios.emv.core.idempotency.IdempotentRequestStore.Begin;
import com.zaxxer.hikari.HikariDataSource;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
class JdbcIdempotentRequestStoreIntegrationTest {

    private static final Duration TTL = Duration.ofMinutes(5);

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(DockerImageName.parse("postgres:16-alpine"));

    private static HikariDataSource dataSource;
    private JdbcTemplate jdbc;
    private JdbcIdempotentRequestStore store;

    @BeforeAll
    static void createPoolAndTable() {
        dataSource = new HikariDataSource();
        dataSource.setJdbcUrl(POSTGRES.getJdbcUrl());
        dataSource.setUsername(POSTGRES.getUsername());
        dataSource.setPassword(POSTGRES.getPassword());
        dataSource.setMaximumPoolSize(16);
        new JdbcTemplate(dataSource).execute("CREATE TABLE IF NOT EXISTS idempotent_requests ("
                + "key VARCHAR(255) PRIMARY KEY, fingerprint VARCHAR(64) NOT NULL, result TEXT, expires_at TIMESTAMP NOT NULL)");
    }

    @AfterAll
    static void closePool() {
        dataSource.close();
    }

    @BeforeEach
    void clean() {
        jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("DELETE FROM idempotent_requests");
        store = new JdbcIdempotentRequestStore(jdbc);
    }

    @Test
    void begin_whenNewKey_thenStarted() {
        assertThat(store.begin("k", "fp", TTL)).isInstanceOf(Begin.Started.class);
    }

    @Test
    void begin_whenInProgressWithSameFingerprint_thenInProgress() {
        store.begin("k", "fp", TTL);

        assertThat(store.begin("k", "fp", TTL)).isInstanceOf(Begin.InProgress.class);
    }

    @Test
    void begin_whenCompleted_thenReplayWithTheStoredResult() {
        store.begin("k", "fp", TTL);
        store.complete("k", "{\"id\":7}", Duration.ofHours(1));

        assertThat(store.begin("k", "fp", TTL)).isEqualTo(new Begin.Replay("{\"id\":7}"));
    }

    @Test
    void begin_whenSameKeyWithAnotherFingerprint_thenConflict() {
        store.begin("k", "fp-a", TTL);
        store.complete("k", "r", Duration.ofHours(1));

        assertThat(store.begin("k", "fp-b", TTL)).isInstanceOf(Begin.Conflict.class);
    }

    @Test
    void begin_whenInProgressExpired_thenStartedAgain() {
        store.begin("k", "fp", Duration.ofMillis(-1));

        assertThat(store.begin("k", "fp", TTL)).isInstanceOf(Begin.Started.class);
    }

    @Test
    void release_whenCalled_thenTheKeyCanStartAgain() {
        store.begin("k", "fp", TTL);
        store.release("k");

        assertThat(store.begin("k", "fp", TTL)).isInstanceOf(Begin.Started.class);
    }

    @Test
    void begin_whenManyReplicasRace_thenExactlyOneStarts() throws Exception {
        int replicas = 8;
        var barrier = new CyclicBarrier(replicas);
        try (var pool = Executors.newFixedThreadPool(replicas)) {
            var futures = IntStream.range(0, replicas).mapToObj(i -> pool.submit(() -> {
                barrier.await(10, TimeUnit.SECONDS);
                return new JdbcIdempotentRequestStore(new JdbcTemplate(dataSource)).begin("race", "fp", TTL);
            })).toList();
            List<Begin> results = new java.util.ArrayList<>();
            for (var f : futures) {
                results.add(f.get(20, TimeUnit.SECONDS));
            }

            assertThat(results).filteredOn(b -> b instanceof Begin.Started).hasSize(1);
            assertThat(results).filteredOn(b -> b instanceof Begin.InProgress).hasSize(replicas - 1);
        }
    }
}
