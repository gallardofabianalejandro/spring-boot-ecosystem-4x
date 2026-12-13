package com.nacionservicios.emv.saga;

public enum SagaStatus {
    RUNNING, WAITING, COMPENSATING, COMPLETED, COMPENSATED, FAILED
}
