package com.nacionservicios.emv.core.idempotency;

import java.time.Duration;

/**
 * Puerto de idempotencia por request: ademas de la clave guarda la huella del pedido y el resultado, para poder
 * responder lo mismo ante un reintento y rechazar la misma clave con otro contenido. Es el contrato de las
 * implementaciones (memoria, JDBC); el servicio usa {@link IdempotentExecutor}.
 */
public interface IdempotentRequestStore {

    /** Decide de forma atomica que hacer con la clave; {@link Begin.Started} significa que quien llama la reclamo. */
    Begin begin(String key, String fingerprint, Duration inProgressTtl);

    /** Guarda el resultado y deja la clave completada durante {@code retention}. */
    void complete(String key, String result, Duration retention);

    /** Libera la clave para que un reintento pueda ejecutar de nuevo (la accion fallo y no dejo efectos). */
    void release(String key);

    sealed interface Begin {

        /** La clave es nueva (o vencio): ejecutar la accion. */
        record Started() implements Begin {
        }

        /** Otra ejecucion con esa clave esta en curso. */
        record InProgress() implements Begin {
        }

        /** Ya se completo con la misma huella: devolver este resultado. */
        record Replay(String result) implements Begin {
        }

        /** La clave existe con otra huella: el cliente reutilizo la clave con otro contenido. */
        record Conflict() implements Begin {
        }
    }
}
