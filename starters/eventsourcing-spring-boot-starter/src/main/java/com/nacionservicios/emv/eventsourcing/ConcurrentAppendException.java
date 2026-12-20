package com.nacionservicios.emv.eventsourcing;

import org.springframework.dao.OptimisticLockingFailureException;

/** Otro escritor agrego eventos al stream desde que se leyo. Se resuelve releyendo y decidiendo de nuevo. */
public class ConcurrentAppendException extends OptimisticLockingFailureException {

    public ConcurrentAppendException(String streamId, long expectedVersion) {
        super("El stream " + streamId + " ya no esta en la version " + expectedVersion);
    }
}
