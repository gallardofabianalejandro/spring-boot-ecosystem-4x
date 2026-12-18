package com.nacionservicios.emv.saga;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;

/** Un Timer `saga.step` por (tipo, paso, clase, resultado): cuenta y mide cada ejecucion. */
public class MicrometerSagaObserver implements SagaObserver {

    private final MeterRegistry registry;

    public MicrometerSagaObserver(MeterRegistry registry) {
        this.registry = registry;
    }

    @Override
    public void step(String type, String step, String kind, String outcome, Duration took) {
        Timer.builder("saga.step").tag("type", type).tag("step", step).tag("kind", kind).tag("outcome", outcome)
                .description("Ejecuciones de pasos y compensaciones de sagas").register(registry).record(took);
    }
}
