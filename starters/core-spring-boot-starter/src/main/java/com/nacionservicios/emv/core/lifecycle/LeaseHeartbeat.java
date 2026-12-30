package com.nacionservicios.emv.core.lifecycle;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Renueva un lease cada tercio de su duracion mientras se ejecuta el trabajo. {@link #close()} no interrumpe ni espera:
 * interrumpir un hilo virtual en plena consulta cierra la conexion, y esperarlo con una fila bloqueada seria un abrazo
 * mortal. La renovacion debe filtrar por version para que una tardia no tenga efecto.
 */
public final class LeaseHeartbeat implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(LeaseHeartbeat.class);

    private final CountDownLatch done = new CountDownLatch(1);

    private LeaseHeartbeat() {
    }

    public static LeaseHeartbeat start(Duration lease, Runnable renew) {
        var heartbeat = new LeaseHeartbeat();
        long period = Math.max(1, lease.toMillis() / 3);
        Thread.ofVirtual().name("lease-heartbeat").start(() -> heartbeat.beat(period, renew));
        return heartbeat;
    }

    private void beat(long periodMillis, Runnable renew) {
        try {
            while (!done.await(periodMillis, TimeUnit.MILLISECONDS)) {
                try {
                    renew.run();
                } catch (RuntimeException e) {
                    log.warn("No se pudo renovar el lease, se reintenta", e);
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public void close() {
        done.countDown();
    }
}
