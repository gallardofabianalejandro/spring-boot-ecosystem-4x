package com.nacionservicios.emv.samples.airag.api.rest;

import com.nacionservicios.emv.samples.airag.api.request.AskRequest;
import com.nacionservicios.emv.samples.airag.domain.model.IngestionSummary;
import com.nacionservicios.emv.samples.airag.domain.model.KnowledgeAnswer;
import com.nacionservicios.emv.samples.airag.domain.port.in.AskKnowledgeUseCase;
import com.nacionservicios.emv.samples.airag.domain.port.in.IngestKnowledgeUseCase;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/knowledge")
public class KnowledgeController {

    private final IngestKnowledgeUseCase ingest;
    private final AskKnowledgeUseCase ask;

    public KnowledgeController(IngestKnowledgeUseCase ingest, AskKnowledgeUseCase ask) {
        this.ingest = ingest;
        this.ask = ask;
    }

    @PostMapping("/ingest")
    public IngestionSummary ingest() {
        return ingest.ingestAll();
    }

    @PostMapping("/ask")
    public KnowledgeAnswer ask(@Valid @RequestBody AskRequest request) {
        return ask.ask(request.question());
    }
}
