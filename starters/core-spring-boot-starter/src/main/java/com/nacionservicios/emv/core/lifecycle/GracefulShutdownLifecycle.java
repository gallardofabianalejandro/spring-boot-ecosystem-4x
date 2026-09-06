package com.nacionservicios.emv.core.lifecycle;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Captura SIGTERM vía el ciclo de vida de Spring (regla dura del proyecto:
 * "Graceful shutdown: capturar SIGTERM con SmartLifecycle o @PreDestroy").
 * Expone {@link #isShuttingDown()} para que los consumers de mensajería y los
 * steps largos puedan chequear el flag entre unidades de trabajo y cortar
 * limpio en el próximo punto seguro, en vez de que el proceso los mate a mitad
 * de una operación no idempotente.
 */
public class GracefulShutdownLifecycle implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(GracefulShutdownLifecycle.class);

    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean shuttingDown = new AtomicBoolean(false);

    @Override
    public void start() {
        running.set(true);
        shuttingDown.set(false);
        log.info("Graceful shutdown lifecycle iniciado");
    }

    @Override
    public void stop() {
        shuttingDown.set(true);
        log.info("SIGTERM/stop recibido — señalizando shutdown a procesos en curso");
        running.set(false);
    }

    @Override
    public boolean isRunning() {
        return running.get();
    }

    /** Consultar en el loop de un consumer o de un step largo antes de tomar la próxima unidad de trabajo. */
    public boolean isShuttingDown() {
        return shuttingDown.get();
    }

    @Override
    public int getPhase() {
        // Fase alta: se detiene temprano en el shutdown, antes que los pools de conexión.
        return Integer.MAX_VALUE - 100;
    }
}
