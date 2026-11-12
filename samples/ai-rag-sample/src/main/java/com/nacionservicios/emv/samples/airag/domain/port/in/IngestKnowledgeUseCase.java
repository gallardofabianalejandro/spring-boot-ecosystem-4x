package com.nacionservicios.emv.samples.airag.domain.port.in;

import com.nacionservicios.emv.samples.airag.domain.model.IngestionSummary;

public interface IngestKnowledgeUseCase {

    /** Ingesta idempotente de todos los .md del directorio configurado. */
    IngestionSummary ingestAll();
}
