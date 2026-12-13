package com.nacionservicios.emv.core.idempotency;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/** Implementacion en memoria: solo vale para una replica y se pierde al reiniciar (ver el store JDBC del starter persistence). */
public class InMemoryIdempotentRequestStore implements IdempotentRequestStore {

    private record Entry(String fingerprint, String result, Instant expiresAt) {

        boolean completed() {
            return result != null;
        }
    }

    private final Map<String, Entry> entries = new ConcurrentHashMap<>();
    private final Clock clock;

    public InMemoryIdempotentRequestStore() {
        this(Clock.systemUTC());
    }

    public InMemoryIdempotentRequestStore(Clock clock) {
        this.clock = clock;
    }

    @Override
    public Begin begin(String key, String fingerprint, Duration inProgressTtl) {
        var decision = new AtomicReference<Begin>();
        Instant now = clock.instant();
        entries.compute(key, (k, current) -> {
            if (current == null || !current.expiresAt().isAfter(now)) {
                decision.set(new Begin.Started());
                return new Entry(fingerprint, null, now.plus(inProgressTtl));
            }
            if (!current.fingerprint().equals(fingerprint)) {
                decision.set(new Begin.Conflict());
            } else if (current.completed()) {
                decision.set(new Begin.Replay(current.result()));
            } else {
                decision.set(new Begin.InProgress());
            }
            return current;
        });
        return decision.get();
    }

    @Override
    public void complete(String key, String result, Duration retention) {
        entries.computeIfPresent(key, (k, current) ->
                new Entry(current.fingerprint(), result, clock.instant().plus(retention)));
    }

    @Override
    public void release(String key) {
        entries.remove(key);
    }
}
