package com.nacionservicios.emv.persistence.inbox;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Inbox transaccional: la marca de "evento ya procesado" y el efecto van en la misma transaccion. Si el efecto falla
 * se revierten las dos cosas y la reentrega del broker lo vuelve a aplicar; si el evento llega de nuevo despues del
 * commit, la marca existe y el efecto no se repite. El ACK al broker va despues de que {@link #process} retorna.
 * <p>
 * La marca es por (consumidor, origen, id del evento): dos consumidores logicos del mismo evento progresan cada uno.
 * Si ya hay una transaccion abierta, se une a ella. Requiere PostgreSQL (INSERT ... ON CONFLICT) y la tabla de
 * {@code db/inbox/inbox.sql}.
 */
public class InboxExecutor {

    private static final String DEFAULT_TABLE = "inbox";
    private static final Pattern TABLE_NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)?");

    /** Identidad de un evento para un consumidor: de que consumidor logico, de que origen y cual id. */
    public record EventKey(String consumer, String source, String eventId) {
    }

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final String insertSql;
    private final String purgeSql;

    public InboxExecutor(JdbcTemplate jdbc, PlatformTransactionManager transactionManager) {
        this(jdbc, transactionManager, DEFAULT_TABLE);
    }

    /**
     * @param tableName tabla, con schema opcional. Se concatena en el SQL, por eso solo se aceptan identificadores simples.
     */
    public InboxExecutor(JdbcTemplate jdbc, PlatformTransactionManager transactionManager, String tableName) {
        if (!TABLE_NAME.matcher(tableName).matches()) {
            throw new IllegalArgumentException("Nombre de tabla invalido para el inbox: " + tableName);
        }
        this.jdbc = jdbc;
        this.transaction = new TransactionTemplate(transactionManager);
        this.insertSql = "INSERT INTO " + tableName + " (consumer, source, event_id) VALUES (?, ?, ?) ON CONFLICT DO NOTHING";
        this.purgeSql = "DELETE FROM " + tableName + " WHERE received_at < ?";
    }

    /**
     * Aplica {@code effect} una sola vez por evento.
     *
     * @return {@code true} si lo aplico; {@code false} si el evento ya estaba procesado (duplicado: no hace nada).
     * @throws RuntimeException lo que lance el efecto: la transaccion se revierte y el evento queda sin marcar.
     */
    public boolean process(EventKey key, Runnable effect) {
        return Boolean.TRUE.equals(transaction.execute(status -> {
            int inserted = jdbc.update(insertSql, key.consumer(), key.source(), key.eventId());
            if (inserted == 0) {
                return false;
            }
            effect.run();
            return true;
        }));
    }

    /** Borra las marcas mas viejas que {@code retention}; usarla solo con una retencion mayor al maximo de reentrega del broker. */
    public int purgeOlderThan(Duration retention) {
        return jdbc.update(purgeSql, Timestamp.from(Instant.now().minus(retention)));
    }
}
