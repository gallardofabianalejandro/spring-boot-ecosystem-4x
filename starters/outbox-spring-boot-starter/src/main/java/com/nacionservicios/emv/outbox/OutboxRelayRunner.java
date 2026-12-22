package com.nacionservicios.emv.outbox;

import com.nacionservicios.emv.core.lifecycle.PollingLifecycle;
import java.time.Duration;

/** Ejecuta el relay cada poll-interval (o apenas se confirma un mensaje) y limpia los enviados cada minuto. */
public class OutboxRelayRunner extends PollingLifecycle {

    private static final Duration CLEANUP_EVERY = Duration.ofMinutes(1);

    private final OutboxRelay relay;

    public OutboxRelayRunner(OutboxRelay relay, Duration pollInterval) {
        super("outbox-relay", pollInterval);
        this.relay = relay;
        maintenance(CLEANUP_EVERY, relay::cleanup);
    }

    @Override
    protected void cycle() {
        relay.poll();
    }
}
