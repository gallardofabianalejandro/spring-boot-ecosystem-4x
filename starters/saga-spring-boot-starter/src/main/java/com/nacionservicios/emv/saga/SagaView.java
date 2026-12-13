package com.nacionservicios.emv.saga;

import java.util.UUID;

/** Estado de una saga para consultas y operacion (intervencion manual de las FAILED). */
public record SagaView(UUID id, String type, String businessKey, SagaStatus status, int stepIndex, int attempts,
                       String lastError) {
}
