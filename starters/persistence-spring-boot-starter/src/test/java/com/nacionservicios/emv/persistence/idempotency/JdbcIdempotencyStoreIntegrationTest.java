package com.nacionservicios.emv.persistence.idempotency;

import static org.assertj.core.api.Assertions.assertThat;

import com.nacionservicios.emv.core.idempotency.IdempotencyStore.IdempotencyStatus;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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

/** El store contra PostgreSQL real: varias réplicas (hilos con su propia conexión) compitiendo por la misma clave. */
@Testcontainers
class JdbcIdempotencyStoreIntegrationTest {

    private static final Duration TTL = Duration.ofMinutes(5);
    private static final int REPLICAS = 8;
    private static final int ROUNDS = 20;

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(DockerImageName.parse("postgres:16-alpine"));

    private static HikariDataSource dataSource;

    private JdbcTemplate jdbc;
    private JdbcIdempotencyStore store;

    @BeforeAll
    static void createPoolAndTable() {
        dataSource = new HikariDataSource();
        dataSource.setJdbcUrl(POSTGRES.getJdbcUrl());
        dataSource.setUsername(POSTGRES.getUsername());
        dataSource.setPassword(POSTGRES.getPassword());
        dataSource.setMaximumPoolSize(REPLICAS * 2);
        new JdbcTemplate(dataSource)
                .execute("CREATE TABLE IF NOT EXISTS idempotency_keys ("
                        + "key VARCHAR(255) PRIMARY KEY, status VARCHAR(20) NOT NULL, expires_at TIMESTAMP NOT NULL)");
    }

    @AfterAll
    static void closePool() {
        dataSource.close();
    }

    @BeforeEach
    void cleanTable() {
        jdbc = new JdbcTemplate(dataSource);
        jdbc.update("DELETE FROM idempotency_keys");
        store = new JdbcIdempotencyStore(jdbc);
    }

    private void insertRow(String key, IdempotencyStatus status, Instant expiresAt) {
        jdbc.update(
                "INSERT INTO idempotency_keys (key, status, expires_at) VALUES (?, ?, ?)",
                key,
                status.name(),
                Timestamp.from(expiresAt));
    }

    private int winnersRacingFor(String key) throws Exception {
        var barrier = new CyclicBarrier(REPLICAS);
        try (var pool = Executors.newFixedThreadPool(REPLICAS)) {
            List<Future<Boolean>> results = IntStream.range(0, REPLICAS)
                    .mapToObj(replica -> pool.submit(() -> {
                        barrier.await(10, TimeUnit.SECONDS);
                        return store.tryAcquire(key, TTL);
                    }))
                    .toList();
            int winners = 0;
            for (Future<Boolean> result : results) {
                if (result.get(30, TimeUnit.SECONDS)) {
                    winners++;
                }
            }
            return winners;
        }
    }

    @Test
    void tryAcquire_whenKeyIsNew_thenFirstWinsAndSecondLoses() {
        assertThat(store.tryAcquire("nueva", TTL)).isTrue();
        assertThat(store.tryAcquire("nueva", TTL)).isFalse();
        assertThat(store.statusOf("nueva")).contains(IdempotencyStatus.IN_PROGRESS);
    }

    @Test
    void tryAcquire_whenKeyAlreadyCompleted_thenLosesEvenIfRetentionPassed() {
        insertRow("terminada", IdempotencyStatus.COMPLETED, Instant.now().minusSeconds(60));

        assertThat(store.tryAcquire("terminada", TTL)).isFalse();
        assertThat(store.statusOf("terminada")).contains(IdempotencyStatus.COMPLETED);
    }

    @Test
    void tryAcquire_whenInProgressHasNotExpired_thenLoses() {
        insertRow("en-curso", IdempotencyStatus.IN_PROGRESS, Instant.now().plusSeconds(300));

        assertThat(store.tryAcquire("en-curso", TTL)).isFalse();
    }

    @Test
    void tryAcquire_whenInProgressExpired_thenReclaimedOnceAndNotAgain() {
        insertRow("vencida", IdempotencyStatus.IN_PROGRESS, Instant.now().minusSeconds(60));

        assertThat(store.tryAcquire("vencida", TTL)).isTrue();
        assertThat(store.tryAcquire("vencida", TTL)).isFalse();
    }

    @Test
    void tryAcquire_whenManyReplicasRaceForNewKey_thenExactlyOneWins() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            assertThat(winnersRacingFor("nueva-" + round)).isEqualTo(1);
        }
    }

    @Test
    void tryAcquire_whenManyReplicasRaceForExpiredKey_thenExactlyOneWins() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            String key = "vencida-" + round;
            insertRow(key, IdempotencyStatus.IN_PROGRESS, Instant.now().minusSeconds(60));

            assertThat(winnersRacingFor(key)).as("ronda %d", round).isEqualTo(1);
        }
    }

    @Test
    void release_whenKeyReleased_thenCanBeAcquiredAgain() {
        store.tryAcquire("liberable", TTL);

        store.release("liberable");

        assertThat(store.statusOf("liberable")).isEmpty();
        assertThat(store.tryAcquire("liberable", TTL)).isTrue();
    }

    @Test
    void markCompleted_whenKeyAcquired_thenStatusIsCompletedAndItCannotBeReacquired() {
        store.tryAcquire("a-completar", TTL);

        store.markCompleted("a-completar");

        assertThat(store.statusOf("a-completar")).contains(IdempotencyStatus.COMPLETED);
        assertThat(store.tryAcquire("a-completar", TTL)).isFalse();
    }
}
