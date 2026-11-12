package com.nacionservicios.emv.samples.airag.domain.port.in;

import com.nacionservicios.emv.samples.airag.domain.model.TicketTriage;

public interface TriageTicketUseCase {

    TicketTriage triage(String message);
}
