package com.nacionservicios.emv.core.retry;

import java.time.Duration;
import java.util.Optional;

/**
 * Reintentos con espera exponencial acotada para trabajo cuyo numero de intento se guarda en la base (outbox, jobs,
 * saga): el reintento lo agenda quien persiste, sin bloquear un hilo. {@code attempt} empieza en 1.
 */
public record Backoff(int maxAttempts, Duration initial, Duration max) {

    private static final int MAX_DOUBLINGS = 20;

    /** Espera antes del proximo intento; vacio si ya no quedan intentos. */
    public Optional<Duration> next(int attempt) {
        if (attempt >= maxAttempts) {
            return Optional.empty();
        }
        Duration delay = initial.multipliedBy(1L << Math.min(attempt - 1, MAX_DOUBLINGS));
        return Optional.of(delay.compareTo(max) > 0 ? max : delay);
    }
}
