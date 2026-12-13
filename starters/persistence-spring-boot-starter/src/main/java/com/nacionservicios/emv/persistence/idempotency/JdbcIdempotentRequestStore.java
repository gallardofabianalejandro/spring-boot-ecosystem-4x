package com.nacionservicios.emv.persistence.idempotency;

import com.nacionservicios.emv.core.idempotency.IdempotentRequestStore;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * {@link IdempotentRequestStore} sobre PostgreSQL. Requiere la tabla (ver {@code db/idempotency/idempotent_requests.sql}).
 * {@link #begin} reclama la clave con una sola sentencia atomica (INSERT ... ON CONFLICT ... WHERE vencida), asi que dos
 * replicas nunca ejecutan la misma clave.
 */
public class JdbcIdempotentRequestStore implements IdempotentRequestStore {

    private static final String DEFAULT_TABLE = "idempotent_requests";
    private static final Pattern TABLE_NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)?");
    private static final int MAX_ATTEMPTS = 3;

    private record Row(String fingerprint, String result) {
    }

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final String claimSql;
    private final String selectSql;
    private final String completeSql;
    private final String deleteSql;

    public JdbcIdempotentRequestStore(JdbcTemplate jdbc) {
        this(jdbc, DEFAULT_TABLE, Clock.systemUTC());
    }

    public JdbcIdempotentRequestStore(JdbcTemplate jdbc, String tableName, Clock clock) {
        if (!TABLE_NAME.matcher(tableName).matches()) {
            throw new IllegalArgumentException("Nombre de tabla invalido para el store de idempotencia: " + tableName);
        }
        this.jdbc = jdbc;
        this.clock = clock;
        this.claimSql = "INSERT INTO " + tableName + " AS r (key, fingerprint, result, expires_at) VALUES (?, ?, NULL, ?) "
                + "ON CONFLICT (key) DO UPDATE SET fingerprint = EXCLUDED.fingerprint, result = NULL, "
                + "expires_at = EXCLUDED.expires_at WHERE r.expires_at <= ?";
        this.selectSql = "SELECT fingerprint, result FROM " + tableName + " WHERE key = ?";
        this.completeSql = "UPDATE " + tableName + " SET result = ?, expires_at = ? WHERE key = ?";
        this.deleteSql = "DELETE FROM " + tableName + " WHERE key = ?";
    }

    @Override
    public Begin begin(String key, String fingerprint, Duration inProgressTtl) {
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            Instant now = clock.instant();
            int claimed = jdbc.update(claimSql, key, fingerprint, Timestamp.from(now.plus(inProgressTtl)), Timestamp.from(now));
            if (claimed == 1) {
                return new Begin.Started();
            }
            Optional<Row> row = find(key);
            if (row.isPresent()) {
                return decide(row.get(), fingerprint);
            }
        }
        throw new IllegalStateException("No se pudo decidir la clave de idempotencia " + key);
    }

    private static Begin decide(Row row, String fingerprint) {
        if (!row.fingerprint().equals(fingerprint)) {
            return new Begin.Conflict();
        }
        return row.result() != null ? new Begin.Replay(row.result()) : new Begin.InProgress();
    }

    @Override
    public void complete(String key, String result, Duration retention) {
        jdbc.update(completeSql, result, Timestamp.from(clock.instant().plus(retention)), key);
    }

    @Override
    public void release(String key) {
        jdbc.update(deleteSql, key);
    }

    private Optional<Row> find(String key) {
        return jdbc.query(selectSql,
                rs -> rs.next() ? Optional.of(new Row(rs.getString("fingerprint"), rs.getString("result"))) : Optional.empty(),
                key);
    }
}
