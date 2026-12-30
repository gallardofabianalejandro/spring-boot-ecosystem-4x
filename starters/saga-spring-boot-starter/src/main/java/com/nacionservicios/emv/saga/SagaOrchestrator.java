package com.nacionservicios.emv.saga;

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
    private static final String EARLY = "EARLY";
    private static final String FORWARD = "FORWARD";
    private static final String COMPENSATE = "COMPENSATE";

    private static final String DUE = "status IN " + ACTIVE + " AND next_run_at <= ? AND (locked_until IS NULL OR locked_until <= ?)";

    private record Claim(UUID id, String type, SagaStatus status, String phase, int stepIndex, int attempts, String data,
                         long version, String lastError) {
    }

    private record Row(String type, SagaStatus status, String phase, int stepIndex, String data, Instant lockedUntil,
                       int attempts) {
        boolean leasedAt(Instant now) {
            return lockedUntil != null && lockedUntil.isAfter(now);
        }

        /** Ya se intento el paso actual: hubo un fallo transitorio o un trabajador cayo con el lease tomado. */
        boolean attempted() {
            return attempts > 0 || lockedUntil != null;
        }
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
    private final SagaObserver observer;
    private final Backoff backoff;

    public SagaOrchestrator(JdbcTemplate jdbc, TransactionTemplate tx, JsonMapper json, SagaProperties props, Clock clock,
                            List<SagaDefinition<?>> definitions) {
        this(jdbc, tx, json, props, clock, definitions, SagaObserver.NOOP);
    }

    public SagaOrchestrator(JdbcTemplate jdbc, TransactionTemplate tx, JsonMapper json, SagaProperties props, Clock clock,
                            List<SagaDefinition<?>> definitions, SagaObserver observer) {
        this.observer = observer;
        this.jdbc = jdbc;
        this.tx = tx;
        this.json = json;
        this.props = props;
        this.backoff = new Backoff(props.maxAttempts(), props.initialBackoff(), props.maxBackoff());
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

    /**
     * Avanza una vez hasta {@code batchSize} sagas vencidas y devuelve cuantas reclamo (0 = nada que hacer ahora). Reclama
     * de a una para que el lease empiece a correr recien cuando el paso se ejecuta.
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
                advance(claim);
            } catch (RuntimeException e) {
                log.error("Saga {}: fallo inesperado al avanzar, el lease vence y se reintenta", claim.id(), e);
            }
        }
        return claimed;
    }

    /**
     * Entrega la senal a una saga que espera ese paso, o que ya llego a el y todavia no paso a WAITING (respuesta mas
     * rapida que el reloj del trabajador). Si la saga todavia esta en un paso anterior, la senal queda registrada y
     * {@code update} se aplica ya a los datos: al llegar a ese paso la saga lo cruza sin esperar (el {@code update} no
     * debe depender de lo que escriban los pasos intermedios). Devuelve false si es duplicada, tardia, de un paso que
     * no espera o si la saga ya no avanza hacia adelante.
     */
    @SuppressWarnings("unchecked")
    public <D> boolean signal(UUID id, String stepName, UnaryOperator<D> update) {
        return Boolean.TRUE.equals(tx.execute(status -> {
            Row row = lock(id);
            if (row == null || !(row.status() == SagaStatus.WAITING || row.status() == SagaStatus.RUNNING)) {
                return false;
            }
            var def = (SagaDefinition<D>) definitions.get(row.type());
            if (def == null) {
                return false;
            }
            int index = row.stepIndex();
            if (!def.steps().get(index).name().equals(stepName)) {
                return earlySignal(def, id, index, row.phase(), stepName, row.data(), update);
            }
            D next = update.apply(read(def, row.data()));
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

    /** Senal para un paso de espera que la saga todavia no alcanzo: se registra en el log y se aplica a los datos. */
    private <D> boolean earlySignal(SagaDefinition<D> def, UUID id, int index, String phase, String stepName, String data,
                                    UnaryOperator<D> update) {
        int target = -1;
        for (int i = index + 1; i < def.steps().size(); i++) {
            if (def.steps().get(i).name().equals(stepName)) {
                target = i;
            }
        }
        if (target < 0 || !def.steps().get(target).awaiting() || !FORWARD.equals(phase) || earlySignalSeen(id, stepName)) {
            return false;
        }
        Instant now = clock.instant();
        jdbc.update("UPDATE saga_instances SET data = ?, version = version + 1, updated_at = ? WHERE id = ?",
                write(update.apply(read(def, data))), ts(now), id);
        record(id, stepName, "SIGNAL", EARLY, null);
        return true;
    }

    private boolean earlySignalSeen(UUID id, String stepName) {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM saga_step_log WHERE saga_id = ? AND step = ? AND kind = 'SIGNAL' AND outcome = ?",
                Integer.class, id, stepName, EARLY);
        return n != null && n > 0;
    }

    /**
     * Cancela una saga que todavia puede deshacerse: la que espera (WAITING) o la que avanza y no tiene un paso en curso.
     * Compensa en orden inverso (incluida la compensacion del paso de espera) y termina en COMPENSATED. Devuelve false si ya
     * termino, si cruzo el pivote, si compensa o esta FAILED (para eso {@link #resume}) o si un trabajador la esta ejecutando.
     */
    @SuppressWarnings("unchecked")
    public boolean cancel(UUID id) {
        return Boolean.TRUE.equals(tx.execute(status -> {
            Row row = lock(id);
            if (row == null || !FORWARD.equals(row.phase())) {
                return false;
            }
            Instant now = clock.instant();
            var def = (SagaDefinition<Object>) definitions.get(row.type());
            boolean waiting = row.status() == SagaStatus.WAITING;
            boolean idle = row.status() == SagaStatus.RUNNING && !row.leasedAt(now);
            int index = row.stepIndex();
            if (def == null || !(waiting || idle) || (def.pivotIndex() >= 0 && index > def.pivotIndex())) {
                return false;
            }
            int first = previousCompensable(def, waiting || row.attempted() ? index : index - 1);
            jdbc.update("UPDATE saga_instances SET status = ?, phase = 'COMPENSATE', step_index = ?, attempts = 0, next_run_at = ?, "
                            + "locked_until = NULL, deadline_at = NULL, last_error = 'Cancelada manualmente', version = version + 1, "
                            + "updated_at = ? WHERE id = ?",
                    (first < 0 ? SagaStatus.COMPENSATED : SagaStatus.COMPENSATING).name(), first < 0 ? index : first,
                    ts(now), ts(now), id);
            record(id, def.steps().get(index).name(), "CANCEL", "OK", null);
            return true;
        }));
    }

    /** Cantidad de sagas por estado (todos los estados, con 0 si no hay). */
    public Map<SagaStatus, Long> countByStatus() {
        Map<SagaStatus, Long> counts = new java.util.EnumMap<>(SagaStatus.class);
        for (SagaStatus s : SagaStatus.values()) {
            counts.put(s, 0L);
        }
        jdbc.query("SELECT status, COUNT(*) AS n FROM saga_instances GROUP BY status",
                rs -> { counts.put(SagaStatus.valueOf(rs.getString("status")), rs.getLong("n")); });
        return counts;
    }

    /**
     * Borra, de a lo sumo {@code limit}, las sagas COMPLETED o COMPENSATED con mas de {@code olderThan} sin cambios, junto
     * con su log. Las que estan en curso o FAILED nunca se borran. Devuelve cuantas borro.
     */
    public int purge(Duration olderThan, int limit) {
        Instant cutoff = clock.instant().minus(olderThan);
        Integer deleted = tx.execute(status -> jdbc.update("WITH doomed AS (SELECT id FROM saga_instances "
                + "WHERE status IN ('COMPLETED','COMPENSATED') AND updated_at < ? ORDER BY updated_at LIMIT ? FOR UPDATE SKIP LOCKED), "
                + "log AS (DELETE FROM saga_step_log WHERE saga_id IN (SELECT id FROM doomed)) "
                + "DELETE FROM saga_instances WHERE id IN (SELECT id FROM doomed)", ts(cutoff), limit));
        return deleted == null ? 0 : deleted;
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

    /** Bloquea la saga hasta el fin de la transaccion en curso; null si no existe. */
    private Row lock(UUID id) {
        return jdbc.query("SELECT type, status, phase, step_index, data, locked_until, attempts FROM saga_instances "
                + "WHERE id = ? FOR UPDATE", (rs, i) -> {
                    Timestamp locked = rs.getTimestamp("locked_until");
                    return new Row(rs.getString("type"), SagaStatus.valueOf(rs.getString("status")), rs.getString("phase"),
                            rs.getInt("step_index"), rs.getString("data"), locked == null ? null : locked.toInstant(),
                            rs.getInt("attempts"));
                }, id).stream().findFirst().orElse(null);
    }

    /** Candidatos del lote, sin lock: cada uno se reclama recien al ejecutarlo. */
    private List<UUID> due() {
        Instant now = clock.instant();
        return tx.execute(status -> jdbc.queryForList("SELECT id FROM saga_instances WHERE " + DUE + " ORDER BY next_run_at LIMIT ?",
                UUID.class, ts(now), ts(now), props.batchSize()));
    }

    private Optional<Claim> claim(UUID id) {
        Instant now = clock.instant();
        return tx.execute(status -> jdbc.query("UPDATE saga_instances s SET locked_until = ?, version = s.version + 1, updated_at = ? "
                        + "WHERE s.id IN (SELECT id FROM saga_instances WHERE id = ? AND " + DUE + " "
                        + "FOR UPDATE SKIP LOCKED) "
                        + "RETURNING s.id, s.type, s.status, s.phase, s.step_index, s.attempts, s.data, s.version, s.last_error",
                (rs, i) -> new Claim(rs.getObject("id", UUID.class), rs.getString("type"),
                        SagaStatus.valueOf(rs.getString("status")), rs.getString("phase"), rs.getInt("step_index"),
                        rs.getInt("attempts"), rs.getString("data"), rs.getLong("version"), rs.getString("last_error")),
                ts(now.plus(props.lease())), ts(now), id, ts(now), ts(now)).stream().findFirst());
    }

    private void renew(Claim c) {
        tx.executeWithoutResult(s -> jdbc.update("UPDATE saga_instances SET locked_until = ? WHERE id = ? AND version = ?",
                ts(clock.instant().plus(props.lease())), c.id(), c.version()));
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
            case WAITING -> failForward(def, c, "TIMEOUT", "Vencio el plazo esperando " + def.steps().get(c.stepIndex()).name(), true);
            case COMPENSATING -> compensate(def, c);
            default -> { }
        }
    }

    private void forward(SagaDefinition<Object> def, Claim c) {
        SagaStep<Object> step = def.steps().get(c.stepIndex());
        Instant now = clock.instant();
        if (step.awaiting()) {
            await(def, c, step);
            return;
        }
        Object data = read(def, c.data());
        var context = new SagaContext<>(c.id(), step.name(), data);
        Object result;
        long started = System.nanoTime();
        try {
            result = step.action().apply(context);
        } catch (SagaStepFailedException e) {
            observe(c, step, "EXECUTE", "FAILED", started);
            failForward(def, c, "EXECUTE", e.getMessage(), false);
            return;
        } catch (RuntimeException e) {
            observe(c, step, "EXECUTE", "RETRY", started);
            transientForward(def, c, e);
            return;
        }
        observe(c, step, "EXECUTE", "OK", started);
        Next next = advanced(def, c, write(result == null ? data : result), now);
        try {
            commit(c, next, step.name(), "EXECUTE", "OK", null, context.commitActions());
        } catch (RuntimeException e) {
            transientForward(def, c, e);
        }
    }

    /** Paso que espera: queda WAITING hasta el plazo, salvo que la senal ya haya llegado. */
    private void await(SagaDefinition<Object> def, Claim c, SagaStep<Object> step) {
        Instant now = clock.instant();
        if (earlySignalSeen(c.id(), step.name())) {
            commit(c, advanced(def, c, c.data(), now), step.name(), "EXECUTE", "SIGNALLED", null);
            return;
        }
        Instant deadline = now.plus(step.awaitTimeout());
        commit(c, new Next(SagaStatus.WAITING, FORWARD, c.stepIndex(), c.data(), 0, deadline, deadline, null),
                step.name(), "EXECUTE", "WAITING", null);
    }

    private static Next advanced(SagaDefinition<?> def, Claim c, String data, Instant now) {
        boolean last = c.stepIndex() + 1 == def.steps().size();
        return new Next(last ? SagaStatus.COMPLETED : SagaStatus.RUNNING, FORWARD,
                last ? c.stepIndex() : c.stepIndex() + 1, data, 0, now, null, null);
    }

    /** Siguiente compensacion desde {@code from} hacia atras; si no queda ninguna, la saga termina COMPENSATED. */
    private static Next compensating(SagaDefinition<?> def, Claim c, int from, String error, Instant now) {
        int target = previousCompensable(def, from);
        return target < 0
                ? new Next(SagaStatus.COMPENSATED, COMPENSATE, c.stepIndex(), c.data(), 0, now, null, error)
                : new Next(SagaStatus.COMPENSATING, COMPENSATE, target, c.data(), 0, now, null, error);
    }

    private void transientForward(SagaDefinition<Object> def, Claim c, RuntimeException e) {
        SagaStep<Object> step = def.steps().get(c.stepIndex());
        int attempts = c.attempts() + 1;
        String error = describe(e);
        backoff.next(attempts).ifPresentOrElse(
                delay -> commit(c, new Next(SagaStatus.RUNNING, FORWARD, c.stepIndex(), c.data(), attempts,
                        clock.instant().plus(delay), null, error), step.name(), "EXECUTE", "RETRY", error),
                () -> failForward(def, c, "EXECUTE", "Agotados los intentos: " + error, true));
    }

    /**
     * Antes del pivote compensa; despues no hay vuelta atras. Con resultado incierto (intentos agotados o plazo vencido)
     * tambien se compensa el paso actual, porque pudo haber hecho su efecto; un fallo de negocio no lo hizo.
     */
    private void failForward(SagaDefinition<Object> def, Claim c, String kind, String error, boolean uncertain) {
        SagaStep<Object> step = def.steps().get(c.stepIndex());
        Instant now = clock.instant();
        if (def.pivotIndex() >= 0 && c.stepIndex() > def.pivotIndex()) {
            commit(c, new Next(SagaStatus.FAILED, FORWARD, c.stepIndex(), c.data(), c.attempts(), now, null, error),
                    step.name(), kind, "FAILED", error);
            return;
        }
        Next next = compensating(def, c, uncertain ? c.stepIndex() : c.stepIndex() - 1, error, now);
        commit(c, next, step.name(), kind, "FAILED", error);
    }

    private void compensate(SagaDefinition<Object> def, Claim c) {
        SagaStep<Object> step = def.steps().get(c.stepIndex());
        Instant now = clock.instant();
        long started = System.nanoTime();
        var context = new SagaContext<>(c.id(), step.name(), read(def, c.data()), c.lastError());
        try {
            step.compensation().accept(context);
        } catch (RuntimeException e) {
            observe(c, step, "COMPENSATE", backoff.next(c.attempts() + 1).isEmpty() ? "FAILED" : "RETRY", started);
            compensationFailed(c, step, e);
            return;
        }
        observe(c, step, "COMPENSATE", "OK", started);
        Next next = compensating(def, c, c.stepIndex() - 1, c.lastError(), now);
        try {
            commit(c, next, step.name(), "COMPENSATE", "OK", null, context.commitActions());
        } catch (RuntimeException e) {
            compensationFailed(c, step, e);
        }
    }

    private void compensationFailed(Claim c, SagaStep<Object> step, RuntimeException e) {
        Instant now = clock.instant();
        int attempts = c.attempts() + 1;
        String error = describe(e);
        backoff.next(attempts).ifPresentOrElse(
                delay -> commit(c, new Next(SagaStatus.COMPENSATING, COMPENSATE, c.stepIndex(), c.data(), attempts,
                        now.plus(delay), null, error), step.name(), "COMPENSATE", "RETRY", error),
                () -> commit(c, new Next(SagaStatus.FAILED, COMPENSATE, c.stepIndex(), c.data(), attempts, now, null, error),
                        step.name(), "COMPENSATE", "FAILED", error));
    }

    private void observe(Claim c, SagaStep<Object> step, String kind, String outcome, long startedNanos) {
        try {
            observer.step(c.type(), step.name(), kind, outcome, Duration.ofNanos(System.nanoTime() - startedNanos));
        } catch (RuntimeException e) {
            log.warn("Saga: el observador de metricas fallo", e);
        }
    }

    private static int previousCompensable(SagaDefinition<?> def, int from) {
        for (int i = from; i >= 0; i--) {
            if (def.steps().get(i).compensable()) {
                return i;
            }
        }
        return -1;
    }

    /** Guarda el resultado solo si nadie retomo la saga mientras tanto (version); si no, se descarta sin tocar nada. */
    private void commit(Claim c, Next n, String step, String kind, String outcome, String error) {
        commit(c, n, step, kind, outcome, error, List.of());
    }

    private void commit(Claim c, Next n, String step, String kind, String outcome, String error, List<Runnable> actions) {
        Instant now = clock.instant();
        boolean saved = Boolean.TRUE.equals(tx.execute(status -> {
            int rows = jdbc.update("UPDATE saga_instances SET status = ?, phase = ?, step_index = ?, data = ?, attempts = ?, "
                            + "next_run_at = ?, deadline_at = ?, last_error = ?, locked_until = NULL, version = version + 1, "
                            + "updated_at = ? WHERE id = ? AND version = ?",
                    n.status().name(), n.phase(), n.stepIndex(), n.data(), n.attempts(), ts(n.nextRunAt()),
                    n.deadlineAt() == null ? null : ts(n.deadlineAt()), n.lastError(), ts(now), c.id(), c.version());
            if (rows == 1) {
                record(c.id(), step, kind, outcome, error);
                actions.forEach(Runnable::run);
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
