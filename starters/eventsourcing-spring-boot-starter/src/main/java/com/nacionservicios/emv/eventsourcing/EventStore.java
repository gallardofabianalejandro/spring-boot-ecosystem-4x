package com.nacionservicios.emv.eventsourcing;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * Almacen append-only. {@link #append} se une a la transaccion del llamador, asi que los eventos, el outbox y una
 * proyeccion en la misma base se confirman juntos.
 */
public class EventStore {

    private static final String SELECT =
            "SELECT position, stream_id, version, event_type, payload, recorded_at FROM event_store ";

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final JsonMapper json;
    private final Clock clock;
    private final Map<String, Class<?>> classByName = new HashMap<>();
    private final Map<Class<?>, String> nameByClass = new HashMap<>();

    public EventStore(JdbcTemplate jdbc, TransactionTemplate tx, JsonMapper json, Clock clock, List<EventType<?>> types) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.json = json;
        this.clock = clock;
        for (EventType<?> type : types) {
            if (classByName.put(type.name(), type.type()) != null || nameByClass.put(type.type(), type.name()) != null) {
                throw new IllegalStateException("EventType repetido: " + type.name() + " / " + type.type().getName());
            }
        }
    }

    /**
     * Agrega los eventos a continuacion de {@code expectedVersion} (0 para un stream nuevo).
     *
     * @return la version del stream despues de agregar
     * @throws ConcurrentAppendException si el stream no esta en esa version
     */
    public long append(String streamId, long expectedVersion, List<?> events) {
        if (events.isEmpty()) {
            return expectedVersion;
        }
        return tx.execute(status -> {
            if (currentVersion(streamId) != expectedVersion) {
                throw new ConcurrentAppendException(streamId, expectedVersion);
            }
            var now = OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
            long version = expectedVersion;
            for (Object event : events) {
                String name = nameByClass.get(event.getClass());
                if (name == null) {
                    throw new IllegalArgumentException("Falta el bean EventType de " + event.getClass().getName());
                }
                try {
                    jdbc.update("INSERT INTO event_store (stream_id, version, event_type, payload, recorded_at) "
                            + "VALUES (?, ?, ?, ?, ?)", streamId, ++version, name, json.writeValueAsString(event), now);
                } catch (DuplicateKeyException e) {
                    // Otro escritor confirmo entre la lectura de la version y este insert.
                    throw new ConcurrentAppendException(streamId, expectedVersion);
                }
            }
            return version;
        });
    }

    public long currentVersion(String streamId) {
        return jdbc.queryForObject("SELECT COALESCE(MAX(version), 0) FROM event_store WHERE stream_id = ?",
                Long.class, streamId);
    }

    public List<StoredEvent> load(String streamId) {
        return jdbc.query(SELECT + "WHERE stream_id = ? ORDER BY version", this::map, streamId);
    }

    /** Reconstruye el estado aplicando los eventos del stream en orden sobre {@code initial}. */
    public <S> Rehydrated<S> rehydrate(String streamId, S initial, BiFunction<S, Object, S> apply) {
        S state = initial;
        long version = 0;
        for (StoredEvent event : load(streamId)) {
            state = apply.apply(state, event.data());
            version = event.version();
        }
        return new Rehydrated<>(state, version);
    }

    /**
     * Lectura de todos los streams para reconstruir una proyeccion. No sirve como suscripcion en vivo: con escritores
     * concurrentes una posicion menor puede confirmarse despues de una mayor. Para publicar en vivo, usar el outbox.
     */
    public List<StoredEvent> readAll(long afterPosition, int limit) {
        return jdbc.query(SELECT + "WHERE position > ? ORDER BY position LIMIT ?", this::map, afterPosition, limit);
    }

    private StoredEvent map(ResultSet rs, int row) throws SQLException {
        String name = rs.getString("event_type");
        Class<?> type = classByName.get(name);
        if (type == null) {
            throw new IllegalStateException("Evento sin EventType registrado: " + name);
        }
        return new StoredEvent(rs.getLong("position"), rs.getString("stream_id"), rs.getLong("version"),
                json.readValue(rs.getString("payload"), type),
                rs.getObject("recorded_at", OffsetDateTime.class).toInstant());
    }
}
