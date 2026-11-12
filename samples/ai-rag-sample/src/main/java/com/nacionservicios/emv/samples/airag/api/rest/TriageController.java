package com.nacionservicios.emv.samples.airag.api.rest;

import com.nacionservicios.emv.samples.airag.api.request.TriageRequest;
import com.nacionservicios.emv.samples.airag.domain.model.TicketTriage;
import com.nacionservicios.emv.samples.airag.domain.port.in.TriageTicketUseCase;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/triage")
public class TriageController {

    private final TriageTicketUseCase triage;

    public TriageController(TriageTicketUseCase triage) {
        this.triage = triage;
    }

    @PostMapping
    public TicketTriage triage(@Valid @RequestBody TriageRequest request) {
        return triage.triage(request.message());
    }
}
