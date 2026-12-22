package com.nacionservicios.emv.outbox;

import java.sql.Timestamp;
import java.time.Clock;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Escribe el mensaje en la misma transaccion del servicio: sin transaccion activa falla, porque ahi no habria atomicidad. */
public class OutboxRecorder {

    private final JdbcTemplate jdbc;
    private final String insertSql;
    private final TraceparentProvider traceparent;
    private final Clock clock;

    private final TransactionSynchronization afterCommit;

    public OutboxRecorder(JdbcTemplate jdbc, String tableName, TraceparentProvider traceparent, Clock clock) {
        this(jdbc, tableName, traceparent, clock, () -> { });
    }

    /** {@code onCommitted} corre una vez por transaccion confirmada que haya registrado mensajes. */
    public OutboxRecorder(JdbcTemplate jdbc, String tableName, TraceparentProvider traceparent, Clock clock,
                          Runnable onCommitted) {
        this.afterCommit = new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                onCommitted.run();
            }
        };
        this.jdbc = jdbc;
        this.insertSql = "INSERT INTO " + OutboxTable.validate(tableName)
                + " (id, destination, message_key, event_type, payload, headers, traceparent, status, attempts,"
                + " next_attempt_at, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, 'PENDING', 0, ?, ?)";
        this.traceparent = traceparent;
        this.clock = clock;
    }

    public void record(OutboxMessage message) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("OutboxRecorder.record requiere una transaccion activa");
        }
        var tp = message.traceparent() != null ? message.traceparent() : traceparent.current();
        var now = Timestamp.from(clock.instant());
        jdbc.update(insertSql, message.id(), message.destination(), message.key(), message.type(), message.payload(),
                OutboxTable.encode(message.headers()), tp, now, now);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(afterCommit);
        }
    }
}
