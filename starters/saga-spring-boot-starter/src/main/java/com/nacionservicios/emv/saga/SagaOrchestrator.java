package com.nacionservicios.emv.saga;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.UnaryOperator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * Motor de sagas orquestadas sobre PostgreSQL. {@link #runDue()} reclama sagas vencidas con un lease
 * ({@code FOR UPDATE SKIP LOCKED}), ejecuta un paso fuera de la transaccion de reclamo y guarda el resultado con control
 * de version: si el lease vencio y otro trabajador retomo, el resultado tardio se descarta. Los pasos deben ser
 * idempotentes (re-ejecutar un paso es posible); {@link SagaContext#idempotencyKey()} ayuda a lograrlo.
 */
public class SagaOrchestrator {

    private static final Logger log = LoggerFactory.getLogger(SagaOrchestrator.class);
    private static final String ACTIVE = "('RUNNING','WAITING','COMPENSATING')";
    private static final String FORWARD = "FORWARD";
    private static final String COMPENSATE = "COMPENSATE";

    private record Claim(UUID id, String type, SagaStatus status, String phase, int stepIndex, int attempts, String data,
                         long version, String lastError) {
    }

    private record Next(SagaStatus status, String phase, int stepIndex, String data, int attempts, Instant nextRunAt,
                        Instant deadlineAt, String lastError) {
    }

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final JsonMapper json;
    private final SagaProperties props;
    private final Clock clock;
    private final Map<String, SagaDefinition<?>> definitions = new HashMap<>();

    public SagaOrchestrator(JdbcTemplate jdbc, TransactionTemplate tx, JsonMapper json, SagaProperties props, Clock clock,
                            List<SagaDefinition<?>> definitions) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.json = json;
        this.props = props;
        this.clock = clock;
        definitions.forEach(d -> this.definitions.put(d.type(), d));
    }

    /** Inicia la saga; con el mismo (tipo, businessKey) devuelve la existente sin tocarla. */
    public <D> UUID start(SagaDefinition<D> def, String businessKey, D data) {
        if (definitions.get(def.type()) == null) {
            throw new IllegalArgumentException("La saga " + def.type() + " no esta registrada como bean");
        }
        Instant now = clock.instant();
        return tx.execute(status -> {
            jdbc.update("INSERT INTO saga_instances (id, type, business_key, status, phase, step_index, data, attempts, "
                            + "next_run_at, version, created_at, updated_at) VALUES (?, ?, ?, 'RUNNING', 'FORWARD', 0, ?, 0, ?, 0, ?, ?) "
                            + "ON CONFLICT (type, business_key) DO NOTHING",
                    UUID.randomUUID(), def.type(), businessKey, write(data), ts(now), ts(now), ts(now));
            return jdbc.queryForObject("SELECT id FROM saga_instances WHERE type = ? AND business_key = ?", UUID.class,
                    def.type(), businessKey);
        });
    }

    /** Procesa un lote de sagas vencidas; devuelve cuantas reclamo (0 = nada que hacer ahora). */
    public int runDue() {
        List<Claim> claims = claim();
        for (Claim claim : claims) {
            try {
                advance(claim);
            } catch (RuntimeException e) {
                log.error("Saga {}: fallo inesperado al avanzar, el lease vence y se reintenta", claim.id(), e);
            }
        }
        return claims.size();
    }

    /**
     * Entrega la senal a una saga que espera ese paso, o que ya llego a el y todavia no paso a WAITING (respuesta mas
     * rapida que el reloj del trabajador); false si no esta en ese paso (duplicada, tardia o de otro paso). Una senal que
     * llega antes de que la saga alcance el paso no se guarda.
     */
    @SuppressWarnings("unchecked")
    public <D> boolean signal(UUID id, String stepName, UnaryOperator<D> update) {
        return Boolean.TRUE.equals(tx.execute(status -> {
            var rows = jdbc.query("SELECT type, status, step_index, data FROM saga_instances WHERE id = ? FOR UPDATE",
                    (rs, i) -> new Object[]{rs.getString("type"), rs.getString("status"), rs.getInt("step_index"),
                            rs.getString("data")}, id);
            String state = rows.isEmpty() ? null : (String) rows.get(0)[1];
            if (!SagaStatus.WAITING.name().equals(state) && !SagaStatus.RUNNING.name().equals(state)) {
                return false;
            }
            var def = (SagaDefinition<D>) definitions.get((String) rows.get(0)[0]);
            int index = (Integer) rows.get(0)[2];
            if (def == null || !def.steps().get(index).name().equals(stepName)) {
                return false;
            }
            D next = update.apply(read(def, (String) rows.get(0)[3]));
            Instant now = clock.instant();
            boolean last = index + 1 == def.steps().size();
            jdbc.update("UPDATE saga_instances SET status = ?, step_index = ?, data = ?, attempts = 0, next_run_at = ?, "
                            + "locked_until = NULL, deadline_at = NULL, version = version + 1, updated_at = ? WHERE id = ?",
                    (last ? SagaStatus.COMPLETED : SagaStatus.RUNNING).name(), last ? index : index + 1, write(next),
                    ts(now), ts(now), id);
            record(id, stepName, "SIGNAL", "OK", null);
            return true;
        }));
    }

    /** Retoma una saga FAILED (intervencion manual) desde el paso donde quedo. */
    public boolean resume(UUID id) {
        Instant now = clock.instant();
        return Integer.valueOf(1).equals(tx.execute(status -> jdbc.update("UPDATE saga_instances SET status = CASE WHEN phase = 'COMPENSATE' THEN 'COMPENSATING' ELSE 'RUNNING' END, "
                + "attempts = 0, next_run_at = ?, locked_until = NULL, version = version + 1, updated_at = ? "
                + "WHERE id = ? AND status = 'FAILED'", ts(now), ts(now), id)));
    }

    public Optional<SagaView> find(UUID id) {
        return jdbc.query(VIEW + " WHERE id = ?", (rs, i) -> view(rs), id).stream().findFirst();
    }

    /** Sagas en FAILED: las que necesitan una persona. */
    public List<SagaView> stuck() {
        return jdbc.query(VIEW + " WHERE status = 'FAILED' ORDER BY updated_at", (rs, i) -> view(rs));
    }

    public <D> D data(SagaDefinition<D> def, UUID id) {
        return read(def, jdbc.queryForObject("SELECT data FROM saga_instances WHERE id = ?", String.class, id));
    }

    public List<SagaLogEntry> history(UUID id) {
        return jdbc.query("SELECT step, kind, outcome FROM saga_step_log WHERE saga_id = ? ORDER BY id",
                (rs, i) -> new SagaLogEntry(rs.getString("step"), rs.getString("kind"), rs.getString("outcome")), id);
    }

    private static final String VIEW = "SELECT id, type, business_key, status, step_index, attempts, last_error FROM saga_instances";

    private static SagaView view(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new SagaView(rs.getObject("id", UUID.class), rs.getString("type"), rs.getString("business_key"),
                SagaStatus.valueOf(rs.getString("status")), rs.getInt("step_index"), rs.getInt("attempts"),
                rs.getString("last_error"));
    }

    private List<Claim> claim() {
        Instant now = clock.instant();
        return tx.execute(status -> jdbc.query("UPDATE saga_instances s SET locked_until = ?, version = s.version + 1, updated_at = ? "
                        + "WHERE s.id IN (SELECT id FROM saga_instances WHERE status IN " + ACTIVE
                        + " AND next_run_at <= ? AND (locked_until IS NULL OR locked_until <= ?) "
                        + "ORDER BY next_run_at LIMIT ? FOR UPDATE SKIP LOCKED) "
                        + "RETURNING s.id, s.type, s.status, s.phase, s.step_index, s.attempts, s.data, s.version, s.last_error",
                (rs, i) -> new Claim(rs.getObject("id", UUID.class), rs.getString("type"),
                        SagaStatus.valueOf(rs.getString("status")), rs.getString("phase"), rs.getInt("step_index"),
                        rs.getInt("attempts"), rs.getString("data"), rs.getLong("version"), rs.getString("last_error")),
                ts(now.plus(props.lease())), ts(now), ts(now), ts(now), props.batchSize()));
    }

    @SuppressWarnings("unchecked")
    private void advance(Claim c) {
        var def = (SagaDefinition<Object>) definitions.get(c.type());
        if (def == null) {
            commit(c, new Next(SagaStatus.FAILED, c.phase(), c.stepIndex(), c.data(), c.attempts(), clock.instant(), null,
                    "Tipo de saga no registrado: " + c.type()), "-", "EXECUTE", "FAILED", "tipo no registrado");
            return;
        }
        switch (c.status()) {
            case RUNNING -> forward(def, c);
            case WAITING -> failForward(def, c, "TIMEOUT", "Vencio el plazo esperando " + def.steps().get(c.stepIndex()).name());
            case COMPENSATING -> compensate(def, c);
            default -> { }
        }
    }

    private void forward(SagaDefinition<Object> def, Claim c) {
        SagaStep<Object> step = def.steps().get(c.stepIndex());
        Instant now = clock.instant();
        if (step.awaiting()) {
            Instant deadline = now.plus(step.awaitTimeout());
            commit(c, new Next(SagaStatus.WAITING, FORWARD, c.stepIndex(), c.data(), 0, deadline, deadline, null),
                    step.name(), "EXECUTE", "WAITING", null);
            return;
        }
        Object data = read(def, c.data());
        Object result;
        try {
            result = step.action().apply(new SagaContext<>(c.id(), step.name(), data));
        } catch (SagaStepFailedException e) {
            failForward(def, c, "EXECUTE", e.getMessage());
            return;
        } catch (RuntimeException e) {
            transientForward(def, c, e);
            return;
        }
        String newData = write(result == null ? data : result);
        int nextIndex = c.stepIndex() + 1;
        Next next = nextIndex == def.steps().size()
                ? new Next(SagaStatus.COMPLETED, FORWARD, c.stepIndex(), newData, 0, now, null, null)
                : new Next(SagaStatus.RUNNING, FORWARD, nextIndex, newData, 0, now, null, null);
        commit(c, next, step.name(), "EXECUTE", "OK", null);
    }

    private void transientForward(SagaDefinition<Object> def, Claim c, RuntimeException e) {
        SagaStep<Object> step = def.steps().get(c.stepIndex());
        int attempts = c.attempts() + 1;
        String error = describe(e);
        if (attempts >= props.maxAttempts()) {
            failForward(def, c, "EXECUTE", "Agotados los intentos: " + error);
            return;
        }
        commit(c, new Next(SagaStatus.RUNNING, FORWARD, c.stepIndex(), c.data(), attempts,
                clock.instant().plus(backoff(attempts)), null, error), step.name(), "EXECUTE", "RETRY", error);
    }

    /** Fallo de negocio (o intentos agotados / plazo vencido): antes del pivote compensa; despues no hay vuelta atras. */
    private void failForward(SagaDefinition<Object> def, Claim c, String kind, String error) {
        SagaStep<Object> step = def.steps().get(c.stepIndex());
        Instant now = clock.instant();
        if (def.pivotIndex() >= 0 && c.stepIndex() > def.pivotIndex()) {
            commit(c, new Next(SagaStatus.FAILED, FORWARD, c.stepIndex(), c.data(), c.attempts(), now, null, error),
                    step.name(), kind, "FAILED", error);
            return;
        }
        int first = previousCompensable(def, c.stepIndex() - 1);
        Next next = first < 0
                ? new Next(SagaStatus.COMPENSATED, COMPENSATE, c.stepIndex(), c.data(), 0, now, null, error)
                : new Next(SagaStatus.COMPENSATING, COMPENSATE, first, c.data(), 0, now, null, error);
        commit(c, next, step.name(), kind, "FAILED", error);
    }

    private void compensate(SagaDefinition<Object> def, Claim c) {
        SagaStep<Object> step = def.steps().get(c.stepIndex());
        Instant now = clock.instant();
        try {
            step.compensation().accept(new SagaContext<>(c.id(), step.name(), read(def, c.data()), c.lastError()));
        } catch (RuntimeException e) {
            int attempts = c.attempts() + 1;
            String error = describe(e);
            if (attempts >= props.maxAttempts()) {
                commit(c, new Next(SagaStatus.FAILED, COMPENSATE, c.stepIndex(), c.data(), attempts, now, null, error),
                        step.name(), "COMPENSATE", "FAILED", error);
            } else {
                commit(c, new Next(SagaStatus.COMPENSATING, COMPENSATE, c.stepIndex(), c.data(), attempts,
                        now.plus(backoff(attempts)), null, error), step.name(), "COMPENSATE", "RETRY", error);
            }
            return;
        }
        int following = previousCompensable(def, c.stepIndex() - 1);
        Next next = following < 0
                ? new Next(SagaStatus.COMPENSATED, COMPENSATE, c.stepIndex(), c.data(), 0, now, null, c.lastError())
                : new Next(SagaStatus.COMPENSATING, COMPENSATE, following, c.data(), 0, now, null, c.lastError());
        commit(c, next, step.name(), "COMPENSATE", "OK", null);
    }

    private static int previousCompensable(SagaDefinition<?> def, int from) {
        for (int i = from; i >= 0; i--) {
            if (def.steps().get(i).compensable()) {
                return i;
            }
        }
        return -1;
    }

    private Duration backoff(int attempts) {
        Duration delay = props.initialBackoff().multipliedBy(1L << Math.min(attempts - 1, 20));
        return delay.compareTo(props.maxBackoff()) > 0 ? props.maxBackoff() : delay;
    }

    /** Guarda el resultado solo si nadie retomo la saga mientras tanto (version); si no, se descarta sin tocar nada. */
    private void commit(Claim c, Next n, String step, String kind, String outcome, String error) {
        Instant now = clock.instant();
        boolean saved = Boolean.TRUE.equals(tx.execute(status -> {
            int rows = jdbc.update("UPDATE saga_instances SET status = ?, phase = ?, step_index = ?, data = ?, attempts = ?, "
                            + "next_run_at = ?, deadline_at = ?, last_error = ?, locked_until = NULL, version = version + 1, "
                            + "updated_at = ? WHERE id = ? AND version = ?",
                    n.status().name(), n.phase(), n.stepIndex(), n.data(), n.attempts(), ts(n.nextRunAt()),
                    n.deadlineAt() == null ? null : ts(n.deadlineAt()), n.lastError(), ts(now), c.id(), c.version());
            if (rows == 1) {
                record(c.id(), step, kind, outcome, error);
            }
            return rows == 1;
        }));
        if (!saved) {
            log.warn("Saga {}: resultado del paso {} descartado, otro trabajador la retomo", c.id(), step);
        }
    }

    private void record(UUID id, String step, String kind, String outcome, String error) {
        jdbc.update("INSERT INTO saga_step_log (saga_id, step, kind, outcome, error, at) VALUES (?, ?, ?, ?, ?, ?)",
                id, step, kind, outcome, error, ts(clock.instant()));
    }

    private static String describe(RuntimeException e) {
        return e.getClass().getSimpleName() + ": " + e.getMessage();
    }

    private <D> D read(SagaDefinition<D> def, String text) {
        return json.readValue(text, def.dataType());
    }

    private String write(Object data) {
        return json.writeValueAsString(data);
    }

    private static Timestamp ts(Instant instant) {
        return Timestamp.from(instant);
    }
}
