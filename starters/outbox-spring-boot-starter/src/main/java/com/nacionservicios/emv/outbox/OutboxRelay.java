package com.nacionservicios.emv.outbox;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** Toma lotes PENDING con SKIP LOCKED, los entrega al sink y marca el resultado, todo en una transaccion. */
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final OutboxSink sink;
    private final OutboxProperties props;
    private final Clock clock;
    private final String selectSql;
    private final String sentSql;
    private final String retrySql;
    private final String failedSql;
    private final String cleanupSql;

    public OutboxRelay(JdbcTemplate jdbc, TransactionTemplate tx, OutboxSink sink, OutboxProperties props, Clock clock) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.sink = sink;
        this.props = props;
        this.clock = clock;
        var t = OutboxTable.validate(props.tableName());
        this.selectSql = "SELECT id, destination, message_key, event_type, payload, headers, traceparent, attempts FROM " + t
                + " WHERE status = 'PENDING' AND next_attempt_at <= ? ORDER BY created_at LIMIT ? FOR UPDATE SKIP LOCKED";
        this.sentSql = "UPDATE " + t + " SET status = 'SENT', attempts = attempts + 1, sent_at = ?, last_error = NULL WHERE id = ?";
        this.retrySql = "UPDATE " + t + " SET attempts = attempts + 1, next_attempt_at = ?, last_error = ? WHERE id = ?";
        this.failedSql = "UPDATE " + t + " SET status = 'FAILED', attempts = attempts + 1, last_error = ? WHERE id = ?";
        this.cleanupSql = "DELETE FROM " + t + " WHERE status = 'SENT' AND sent_at < ?";
    }

    /**
     * Procesa un lote; devuelve cuantos mensajes se entregaron. Ante el primer fallo corta el lote: con el broker caido
     * no se espera el timeout de cada mensaje con la transaccion y los locks tomados.
     */
    public int poll() {
        Integer delivered = tx.execute(status -> {
            var now = clock.instant();
            var rows = jdbc.query(selectSql, (rs, i) -> new Row(rs.getObject("id", UUID.class),
                    new OutboxMessage(rs.getObject("id", UUID.class), rs.getString("destination"),
                            rs.getString("message_key"), rs.getString("event_type"), rs.getString("payload"),
                            OutboxTable.decode(rs.getString("headers")), rs.getString("traceparent")),
                    rs.getInt("attempts")), Timestamp.from(now), props.batchSize());
            int ok = 0;
            for (Row row : rows) {
                try {
                    sink.send(row.message());
                    jdbc.update(sentSql, Timestamp.from(clock.instant()), row.id());
                    ok++;
                } catch (Exception e) {
                    fail(row, e);
                    break;
                }
            }
            return ok;
        });
        return delivered == null ? 0 : delivered;
    }

    private void fail(Row row, Exception e) {
        int attempt = row.attempts() + 1;
        var error = String.valueOf(e.getMessage());
        error = error.length() > 500 ? error.substring(0, 500) : error;
        if (attempt >= props.maxAttempts()) {
            log.error("Outbox: mensaje {} agoto {} intentos", row.id(), attempt, e);
            jdbc.update(failedSql, error, row.id());
        } else {
            log.warn("Outbox: fallo el envio de {} (intento {})", row.id(), attempt, e);
            jdbc.update(retrySql, Timestamp.from(clock.instant().plus(backoff(attempt))), error, row.id());
        }
    }

    Duration backoff(int attempt) {
        long factor = 1L << Math.min(attempt - 1, 20);
        var delay = props.initialBackoff().multipliedBy(factor);
        return delay.compareTo(props.maxBackoff()) > 0 ? props.maxBackoff() : delay;
    }

    /** Borra los SENT mas viejos que la retencion; devuelve cuantos. */
    public int cleanup() {
        return jdbc.update(cleanupSql, Timestamp.from(clock.instant().minus(props.retention())));
    }

    private record Row(UUID id, OutboxMessage message, int attempts) {
    }

}
