package com.nacionservicios.emv.core.idempotency;

import java.time.Duration;
import java.util.function.Supplier;

/**
 * Ejecuta una accion como maximo una vez por clave: el reintento con la misma clave y huella devuelve el resultado
 * guardado, con otra huella falla, y si la accion falla la clave se libera. No abre transacciones: si la accion
 * y la implementacion del store comparten la base, el servicio decide el limite transaccional.
 */
public class IdempotentExecutor {

    public static final Duration DEFAULT_IN_PROGRESS_TTL = Duration.ofMinutes(5);
    public static final Duration DEFAULT_RETENTION = Duration.ofHours(24);

    private final IdempotentRequestStore store;
    private final Duration inProgressTtl;
    private final Duration retention;

    public IdempotentExecutor(IdempotentRequestStore store) {
        this(store, DEFAULT_IN_PROGRESS_TTL, DEFAULT_RETENTION);
    }

    public IdempotentExecutor(IdempotentRequestStore store, Duration inProgressTtl, Duration retention) {
        this.store = store;
        this.inProgressTtl = inProgressTtl;
        this.retention = retention;
    }

    public record Result<T>(T value, boolean replayed) {
    }

    public <T> Result<T> execute(String key, String fingerprint, Supplier<T> action, ResultCodec<T> codec) {
        return switch (store.begin(key, fingerprint, inProgressTtl)) {
            case IdempotentRequestStore.Begin.Replay replay -> new Result<>(codec.decode(replay.result()), true);
            case IdempotentRequestStore.Begin.Conflict ignored -> throw new IdempotencyConflictException(key);
            case IdempotentRequestStore.Begin.InProgress ignored -> throw new RequestInProgressException(key);
            case IdempotentRequestStore.Begin.Started ignored -> run(key, action, codec);
        };
    }

    private <T> Result<T> run(String key, Supplier<T> action, ResultCodec<T> codec) {
        T value;
        try {
            value = action.get();
        } catch (RuntimeException e) {
            store.release(key);
            throw e;
        }
        store.complete(key, codec.encode(value), retention);
        return new Result<>(value, false);
    }
}
