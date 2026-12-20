package com.nacionservicios.emv.eventsourcing;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "app.infra.eventsourcing")
public record EventSourcingProperties(@DefaultValue("true") boolean enabled) {
}
