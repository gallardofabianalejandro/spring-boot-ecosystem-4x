package com.nacionservicios.emv.samples.airag.domain.model;

/** fullyDecided=false: alguna pregunta quedo sin decidir; un humano debe revisar el ticket. */
public record TicketTriage(String team, boolean urgent, double severity, boolean fullyDecided, String provider) {}
