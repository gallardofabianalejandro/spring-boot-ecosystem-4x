package com.nacionservicios.emv.jobs;

import com.nacionservicios.emv.core.lifecycle.LeaseHeartbeat;
import com.nacionservicios.emv.core.retry.Backoff;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Cola de trabajos sobre PostgreSQL. {@link #runDue()} reclama trabajos vencidos con un lease (SKIP LOCKED), ejecuta el
 * handler fuera de la transaccion y guarda el resultado con control de version: si el lease vencio y otro worker retomo
 * el trabajo, el resultado tardio se descarta.
 */
public class JobQueue {

    private static final Logger log = LoggerFactory.getLogger(JobQueue.class);
    private static final String COLUMNS = "id, type, dedupe_key, status, attempts, last_error";

    private static final String DUE = "next_run_at <= ? AND (status = 'PENDING' OR (status = 'RUNNING' AND locked_until <= ?))";

    private record Claim(UUID id, String type, String payload, int attempts, long version) {
    }

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final JobProperties props;
    private final Clock clock;
    private final Map<String, JobHandler> handlers = new HashMap<>();

    public JobQueue(JdbcTemplate jdbc, TransactionTemplate tx, JobProperties props, Clock clock, List<JobHandler> handlers) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.props = props;
        this.clock = clock;
        handlers.forEach(h -> this.handlers.put(h.type(), h));
    }

    /** Encola ya; con el mismo (tipo, dedupeKey) devuelve el trabajo existente sin tocarlo. */
    public UUID enqueue(String type, String dedupeKey, String payload) {
        return enqueueAt(type, dedupeKey, payload, clock.instant());
    }

    public UUID enqueueAt(String type, String dedupeKey, String payload, Instant runAt) {
        Instant now = clock.instant();
        return tx.execute(status -> {
            jdbc.update("INSERT INTO jobs (id, type, dedupe_key, payload, status, attempts, next_run_at, version, created_at, updated_at) "
                            + "VALUES (?, ?, ?, ?, 'PENDING', 0, ?, 0, ?, ?) ON CONFLICT (type, dedupe_key) DO NOTHING",
                    UUID.randomUUID(), type, dedupeKey, payload, ts(runAt), ts(now), ts(now));
            return dedupeKey == null
                    ? jdbc.queryForObject("SELECT id FROM jobs WHERE type = ? AND dedupe_key IS NULL ORDER BY created_at DESC, id LIMIT 1",
                            UUID.class, type)
                    : jdbc.queryForObject("SELECT id FROM jobs WHERE type = ? AND dedupe_key = ?", UUID.class, type, dedupeKey);
        });
    }

    /**
     * Procesa hasta {@code batchSize} trabajos vencidos y devuelve cuantos reclamo (0 = nada que hacer ahora). Reclama
     * de a uno para que el lease empiece a correr recien cuando el trabajo se ejecuta.
     */
    public int runDue() {
        int claimed = 0;
        for (UUID id : due()) {
            Optional<Claim> next = claim(id);
            if (next.isEmpty()) {
                continue;
            }
            Claim claim = next.get();
            claimed++;
            try (var lease = LeaseHeartbeat.start(props.lease(), () -> renew(claim))) {
                execute(claim);
            } catch (RuntimeException e) {
                log.error("Job {}: fallo inesperado, el lease vence y se reintenta", claim.id(), e);
            }
        }
        return claimed;
    }

    public Optional<JobView> find(UUID id) {
        return jdbc.query("SELECT " + COLUMNS + " FROM jobs WHERE id = ?", (rs, i) -> view(rs), id).stream().findFirst();
    }

    /** Trabajos en FAILED: los que necesitan una persona. */
    public List<JobView> stuck() {
        return jdbc.query("SELECT " + COLUMNS + " FROM jobs WHERE status = 'FAILED' ORDER BY updated_at", (rs, i) -> view(rs));
    }

    /** Reencola un trabajo FAILED (intervencion manual). */
    public boolean retry(UUID id) {
        Instant now = clock.instant();
        return Integer.valueOf(1).equals(tx.execute(status -> jdbc.update(
                "UPDATE jobs SET status = 'PENDING', attempts = 0, next_run_at = ?, locked_until = NULL, version = version + 1, "
                        + "updated_at = ? WHERE id = ? AND status = 'FAILED'", ts(now), ts(now), id)));
    }

    /** Candidatos del lote, sin lock: cada uno se reclama recien al ejecutarlo. */
    private List<UUID> due() {
        Instant now = clock.instant();
        return tx.execute(status -> jdbc.queryForList("SELECT id FROM jobs WHERE " + DUE + " ORDER BY next_run_at LIMIT ?",
                UUID.class, ts(now), ts(now), props.batchSize()));
    }

    private Optional<Claim> claim(UUID id) {
        Instant now = clock.instant();
        return tx.execute(status -> jdbc.query("UPDATE jobs j SET status = 'RUNNING', locked_until = ?, version = j.version + 1, updated_at = ? "
                        + "WHERE j.id IN (SELECT id FROM jobs WHERE id = ? AND " + DUE + " "
                        + "FOR UPDATE SKIP LOCKED) "
                        + "RETURNING j.id, j.type, j.payload, j.attempts, j.version",
                (rs, i) -> new Claim(rs.getObject("id", UUID.class), rs.getString("type"), rs.getString("payload"),
                        rs.getInt("attempts"), rs.getLong("version")),
                ts(now.plus(props.lease())), ts(now), id, ts(now), ts(now)).stream().findFirst());
    }

    private void renew(Claim c) {
        tx.executeWithoutResult(s -> jdbc.update("UPDATE jobs SET locked_until = ? WHERE id = ? AND version = ?",
                ts(clock.instant().plus(props.lease())), c.id(), c.version()));
    }

    private void execute(Claim c) {
        var handler = handlers.get(c.type());
        if (handler == null) {
            finish(c, "FAILED", c.attempts(), clock.instant(), "Sin handler para el tipo: " + c.type());
            return;
        }
        int attempt = c.attempts() + 1;
        try {
            handler.handle(new JobContext(c.id(), c.type(), c.payload(), attempt));
        } catch (RuntimeException e) {
            fail(c, attempt, e);
            return;
        }
        finish(c, "DONE", attempt, clock.instant(), null);
    }

    private void fail(Claim c, int attempt, RuntimeException e) {
        String error = e.getClass().getSimpleName() + ": " + e.getMessage();
        new Backoff(props.maxAttempts(), props.initialBackoff(), props.maxBackoff()).next(attempt).ifPresentOrElse(delay -> {
            log.warn("Job {} ({}): fallo el intento {}, se reintenta", c.id(), c.type(), attempt, e);
            finish(c, "PENDING", attempt, clock.instant().plus(delay), error);
        }, () -> {
            log.error("Job {} ({}): agotados los intentos", c.id(), c.type(), e);
            finish(c, "FAILED", attempt, clock.instant(), "Agotados los intentos: " + error);
        });
    }

    /** Guarda el resultado solo si nadie retomo el trabajo mientras tanto (version); si no, se descarta. */
    private void finish(Claim c, String status, int attempts, Instant nextRunAt, String error) {
        Instant now = clock.instant();
        int rows = tx.execute(s -> jdbc.update("UPDATE jobs SET status = ?, attempts = ?, next_run_at = ?, last_error = ?, locked_until = NULL, "
                        + "version = version + 1, updated_at = ? WHERE id = ? AND version = ?",
                status, attempts, ts(nextRunAt), error, ts(now), c.id(), c.version()));
        if (rows == 0) {
            log.warn("Job {}: resultado descartado, otro worker lo retomo", c.id());
        }
    }

    private static JobView view(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new JobView(rs.getObject("id", UUID.class), rs.getString("type"), rs.getString("dedupe_key"),
                JobStatus.valueOf(rs.getString("status")), rs.getInt("attempts"), rs.getString("last_error"));
    }

    private static Timestamp ts(Instant instant) {
        return Timestamp.from(instant);
    }
}
