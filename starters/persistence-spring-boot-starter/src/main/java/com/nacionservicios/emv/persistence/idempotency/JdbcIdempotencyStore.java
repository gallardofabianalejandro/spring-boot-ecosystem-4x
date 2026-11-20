package com.nacionservicios.emv.persistence.idempotency;

import com.nacionservicios.emv.core.idempotency.IdempotencyStore;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Implementación distribuida de {@link IdempotencyStore} sobre una tabla
 * propia (no requiere el starter de Redis). Requiere la migración:
 *
 * <pre>{@code
 * CREATE TABLE idempotency_keys (
 *   key         VARCHAR(255) PRIMARY KEY,
 *   status      VARCHAR(20)  NOT NULL,
 *   expires_at  TIMESTAMP    NOT NULL
 * );
 * }</pre>
 *
 * {@link #tryAcquire} es una sola sentencia atómica ({@code INSERT ... ON CONFLICT ... DO UPDATE ... WHERE}),
 * así que dos réplicas nunca ganan la misma clave. Requiere PostgreSQL.
 * <p>
 * Opt-in explícito vía {@code app.infra.persistence.idempotency.enabled=true}
 * — sin esa property el default sigue siendo el
 * {@code InMemoryIdempotencyStore} del core (o el de Redis, si conviven).
 */
public class JdbcIdempotencyStore implements IdempotencyStore {

    private static final String SELECT_SQL = "SELECT status, expires_at FROM idempotency_keys WHERE key = ?";
    // Una sola sentencia: inserta, o reclama la fila si no está COMPLETED y ya venció. Filas afectadas: 1 = ganó, 0 =
    // perdió.
    private static final String ACQUIRE_SQL = """
            INSERT INTO idempotency_keys (key, status, expires_at) VALUES (?, ?, ?)
            ON CONFLICT (key) DO UPDATE SET status = EXCLUDED.status, expires_at = EXCLUDED.expires_at
            WHERE idempotency_keys.status <> ? AND idempotency_keys.expires_at <= ?
            """;
    private static final String UPDATE_SQL = "UPDATE idempotency_keys SET status = ?, expires_at = ? WHERE key = ?";
    private static final String DELETE_SQL = "DELETE FROM idempotency_keys WHERE key = ?";
    private static final Duration COMPLETED_RETENTION = Duration.ofDays(365);

    private final JdbcTemplate jdbcTemplate;

    public JdbcIdempotencyStore(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public boolean tryAcquire(String idempotencyKey, Duration ttl) {
        Instant now = Instant.now();
        int affected = jdbcTemplate.update(
                ACQUIRE_SQL,
                idempotencyKey,
                IdempotencyStatus.IN_PROGRESS.name(),
                Timestamp.from(now.plus(ttl)),
                IdempotencyStatus.COMPLETED.name(),
                Timestamp.from(now));
        return affected == 1;
    }

    @Override
    public void markCompleted(String idempotencyKey) {
        jdbcTemplate.update(
                UPDATE_SQL,
                IdempotencyStatus.COMPLETED.name(),
                Timestamp.from(Instant.now().plus(COMPLETED_RETENTION)),
                idempotencyKey);
    }

    @Override
    public void release(String idempotencyKey) {
        jdbcTemplate.update(DELETE_SQL, idempotencyKey);
    }

    @Override
    public Optional<IdempotencyStatus> statusOf(String idempotencyKey) {
        return findRow(idempotencyKey).map(row -> IdempotencyStatus.valueOf(row.status()));
    }

    private Optional<Row> findRow(String idempotencyKey) {
        return jdbcTemplate.query(
                SELECT_SQL,
                rs -> rs.next()
                        ? Optional.of(new Row(
                                rs.getString("status"),
                                rs.getTimestamp("expires_at").toInstant()))
                        : Optional.empty(),
                idempotencyKey);
    }

    private record Row(String status, Instant expiresAt) {}
}
