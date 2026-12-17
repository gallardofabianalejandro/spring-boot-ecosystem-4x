package com.nacionservicios.emv.webhook;

import java.util.UUID;

public record WebhookEvent(UUID id, String provider, String eventId, byte[] payload) {
}
