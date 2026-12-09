package com.nacionservicios.emv.persistence.idempotency;

import com.nacionservicios.emv.core.idempotency.IdempotencyStore;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.regex.Pattern;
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

    private static final String DEFAULT_TABLE = "idempotency_keys";
    private static final Pattern TABLE_NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)?");
    private static final Duration COMPLETED_RETENTION = Duration.ofDays(365);

    private final JdbcTemplate jdbcTemplate;
    private final String selectSql;
    private final String acquireSql;
    private final String updateSql;
    private final String deleteSql;

    public JdbcIdempotencyStore(JdbcTemplate jdbcTemplate) {
        this(jdbcTemplate, DEFAULT_TABLE);
    }

    /**
     * @param tableName tabla, con schema opcional ({@code ordering.idempotency_keys}). Se concatena en el SQL, por
     *     eso solo se aceptan identificadores simples.
     */
    public JdbcIdempotencyStore(JdbcTemplate jdbcTemplate, String tableName) {
        if (!TABLE_NAME.matcher(tableName).matches()) {
            throw new IllegalArgumentException("Nombre de tabla invalido para el store de idempotencia: " + tableName);
        }
        this.jdbcTemplate = jdbcTemplate;
        this.selectSql = "SELECT status, expires_at FROM " + tableName + " WHERE key = ?";
        // Una sola sentencia: inserta, o reclama la fila si no esta COMPLETED y ya vencio. 1 fila afectada = gano.
        this.acquireSql = "INSERT INTO " + tableName + " AS k (key, status, expires_at) VALUES (?, ?, ?) "
                + "ON CONFLICT (key) DO UPDATE SET status = EXCLUDED.status, expires_at = EXCLUDED.expires_at "
                + "WHERE k.status <> ? AND k.expires_at <= ?";
        this.updateSql = "UPDATE " + tableName + " SET status = ?, expires_at = ? WHERE key = ?";
        this.deleteSql = "DELETE FROM " + tableName + " WHERE key = ?";
    }

    @Override
    public boolean tryAcquire(String idempotencyKey, Duration ttl) {
        Instant now = Instant.now();
        int affected = jdbcTemplate.update(
                acquireSql,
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
                updateSql,
                IdempotencyStatus.COMPLETED.name(),
                Timestamp.from(Instant.now().plus(COMPLETED_RETENTION)),
                idempotencyKey);
    }

    @Override
    public void release(String idempotencyKey) {
        jdbcTemplate.update(deleteSql, idempotencyKey);
    }

    @Override
    public Optional<IdempotencyStatus> statusOf(String idempotencyKey) {
        return findRow(idempotencyKey).map(row -> IdempotencyStatus.valueOf(row.status()));
    }

    private Optional<Row> findRow(String idempotencyKey) {
        return jdbcTemplate.query(
                selectSql,
                rs -> rs.next()
                        ? Optional.of(new Row(
                                rs.getString("status"),
                                rs.getTimestamp("expires_at").toInstant()))
                        : Optional.empty(),
                idempotencyKey);
    }

    private record Row(String status, Instant expiresAt) {}
}
