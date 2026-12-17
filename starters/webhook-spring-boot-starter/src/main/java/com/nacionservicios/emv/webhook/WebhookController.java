package com.nacionservicios.emv.webhook;

import jakarta.servlet.http.HttpServletRequest;
import java.util.HashMap;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Recibe el cuerpo como bytes (sin parsearlo), verifica la firma, guarda y recien entonces responde 200. */
@RestController
public class WebhookController {

    private final WebhookProperties props;
    private final WebhookVerifier verifier;
    private final WebhookInbox inbox;

    public WebhookController(WebhookProperties props, WebhookVerifier verifier, WebhookInbox inbox) {
        this.props = props;
        this.verifier = verifier;
        this.inbox = inbox;
    }

    @PostMapping("/webhooks/{provider}")
    public ResponseEntity<String> receive(@PathVariable String provider, @RequestBody byte[] body, HttpServletRequest request) {
        var config = props.providers().get(provider);
        if (config == null) {
            return ResponseEntity.notFound().build();
        }
        Map<String, String> headers = new HashMap<>();
        request.getHeaderNames().asIterator().forEachRemaining(n -> headers.put(n.toLowerCase(), request.getHeader(n)));
        if (!verifier.verify(config, headers, body).valid()) {
            return ResponseEntity.status(401).build();
        }
        String eventId = headers.get(config.eventIdHeader().toLowerCase());
        if (eventId == null || eventId.isBlank()) {
            return ResponseEntity.badRequest().build();
        }
        var result = inbox.accept(provider, eventId, body);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON)
                .body("{\"status\":\"" + (result == WebhookInbox.Result.ACCEPTED ? "accepted" : "duplicate") + "\"}");
    }
}
