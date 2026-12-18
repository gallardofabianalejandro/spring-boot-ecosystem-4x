package com.nacionservicios.emv.saga;

import java.time.Duration;

/** Se entera de cada ejecucion de un paso o compensacion (para metricas); no debe lanzar excepciones. */
@FunctionalInterface
public interface SagaObserver {

    SagaObserver NOOP = (type, step, kind, outcome, took) -> { };

    /** {@code kind}: EXECUTE o COMPENSATE; {@code outcome}: OK, RETRY o FAILED. */
    void step(String type, String step, String kind, String outcome, Duration took);
}
