package com.nacionservicios.emv.errorhandling.web;

import com.nacionservicios.emv.errorhandling.autoconfigure.ErrorHandlingProperties;
import java.net.URI;
import java.time.Instant;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;

/**
 * Arma los Problem Details (RFC 9457) de la API con la forma del starter: errorCode, type y timestamp. Cada modulo
 * tiene su handler para sus excepciones y usa esta fabrica para que todos respondan igual.
 */
public class ProblemFactory {

    private static final String RETRY_AFTER_SECONDS = "5";

    private final ErrorHandlingProperties properties;

    public ProblemFactory(ErrorHandlingProperties properties) {
        this.properties = properties;
    }

    public ResponseEntity<ProblemDetail> problem(HttpStatus status, String errorCode, @Nullable String detail) {
        var body = ProblemDetail.forStatusAndDetail(status, detail);
        body.setProperty("timestamp", Instant.now());
        if (properties.exposeErrorCodes()) {
            body.setType(URI.create(properties.buildErrorTypeUri(errorCode)));
            body.setProperty("errorCode", errorCode);
        }
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(body);
    }

    /** Para dependencias caidas (503): le dice al cliente cuando volver a intentar. */
    public ResponseEntity<ProblemDetail> withRetryAfter(ResponseEntity<ProblemDetail> response) {
        return ResponseEntity.status(response.getStatusCode())
                .header(HttpHeaders.RETRY_AFTER, RETRY_AFTER_SECONDS)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(response.getBody());
    }
}
