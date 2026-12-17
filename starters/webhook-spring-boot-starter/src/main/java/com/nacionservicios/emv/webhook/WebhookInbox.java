package com.nacionservicios.emv.webhook;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** Guarda cada entrega una sola vez por (proveedor, id de evento); el procesamiento corre despues, desde esta tabla. */
public class WebhookInbox {

    public enum Result { ACCEPTED, DUPLICATE }

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final Clock clock;

    public WebhookInbox(JdbcTemplate jdbc, TransactionTemplate tx, Clock clock) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.clock = clock;
    }

    public Result accept(String provider, String eventId, byte[] payload) {
        Integer rows = tx.execute(s -> jdbc.update(
                "INSERT INTO webhook_events (id, provider, event_id, payload, status, received_at) VALUES (?, ?, ?, ?, 'RECEIVED', ?) "
                        + "ON CONFLICT (provider, event_id) DO NOTHING",
                UUID.randomUUID(), provider, eventId, payload, Timestamp.from(clock.instant())));
        return Integer.valueOf(1).equals(rows) ? Result.ACCEPTED : Result.DUPLICATE;
    }

    public List<WebhookEvent> pending(int limit) {
        return jdbc.query("SELECT id, provider, event_id, payload FROM webhook_events WHERE status = 'RECEIVED' ORDER BY received_at, id LIMIT ?",
                (rs, i) -> new WebhookEvent(rs.getObject("id", UUID.class), rs.getString("provider"), rs.getString("event_id"),
                        rs.getBytes("payload")), limit);
    }

    public boolean markProcessed(UUID id) {
        return Integer.valueOf(1).equals(tx.execute(s -> jdbc.update(
                "UPDATE webhook_events SET status = 'PROCESSED', processed_at = ? WHERE id = ? AND status = 'RECEIVED'",
                Timestamp.from(clock.instant()), id)));
    }
}
