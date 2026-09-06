package com.nacionservicios.emv.errorhandling.handler;

import com.nacionservicios.emv.errorhandling.autoconfigure.ErrorHandlingProperties;
import com.nacionservicios.emv.errorhandling.domain.BaseDomainException;
import com.nacionservicios.emv.errorhandling.domain.ValidationException;
import io.micrometer.tracing.Tracer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;
import java.time.Instant;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Port de {@code GlobalExceptionHandler} 3.x. Fix respecto del original:
 * {@link Tracer} llega por {@link ObjectProvider} en el constructor en vez de
 * {@code @Autowired(required = false)} en el field — evita depender del orden
 * de inyección post-construcción para un colaborador opcional.
 */
@RestControllerAdvice
@Order(Ordered.LOWEST_PRECEDENCE)
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private final ErrorHandlingProperties properties;
    private final ObjectProvider<Tracer> tracerProvider;

    public GlobalExceptionHandler(ErrorHandlingProperties properties, ObjectProvider<Tracer> tracerProvider) {
        this.properties = properties;
        this.tracerProvider = tracerProvider;
    }

    @ExceptionHandler(BaseDomainException.class)
    public ResponseEntity<ProblemDetail> handleDomainException(BaseDomainException ex) {
        var errorCode = ex.errorCode();
        ProblemDetail body = problemDetail(errorCode.httpStatus(), ex.getMessage(), errorCode.code());
        logWithMdcPreserved(() -> log.error("Domain exception: {}", errorCode.code(), ex));
        return ResponseEntity.status(errorCode.httpStatus()).body(body);
    }

    @ExceptionHandler(ValidationException.class)
    public ResponseEntity<ProblemDetail> handleValidationException(ValidationException ex) {
        ProblemDetail body = problemDetail(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage(), ex.errorCode().code());
        body.setProperty("fieldErrors", redact(ex.fieldErrors()));
        body.setProperty("globalErrors", ex.globalErrors());
        logWithMdcPreserved(() -> log.warn("Validation exception: {} campos", ex.fieldErrors().size()));
        return ResponseEntity.unprocessableEntity().body(body);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> handleMethodArgumentNotValid(MethodArgumentNotValidException ex) {
        Map<String, String> fieldErrors = ex.getBindingResult().getFieldErrors().stream()
                .collect(Collectors.toMap(FieldError::getField,
                        fe -> fe.getDefaultMessage() != null ? fe.getDefaultMessage() : "inválido",
                        (a, b) -> a));
        ProblemDetail body = problemDetail(HttpStatus.UNPROCESSABLE_ENTITY, "Error de validación", "VALIDATION_ERROR");
        body.setProperty("fieldErrors", redact(fieldErrors));
        logWithMdcPreserved(() -> log.warn("MethodArgumentNotValidException: {} campos", fieldErrors.size()));
        return ResponseEntity.unprocessableEntity().body(body);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleGenericException(Exception ex) {
        ProblemDetail body = problemDetail(HttpStatus.INTERNAL_SERVER_ERROR,
                properties.includeStackTrace() ? ex.getMessage() : "Error interno inesperado",
                "INTERNAL_SERVER_ERROR");
        if (properties.includeCause() && ex.getCause() != null) {
            body.setProperty("cause", ex.getCause().getMessage());
        }
        logWithMdcPreserved(() -> log.error("Unhandled exception", ex));
        return ResponseEntity.internalServerError().body(body);
    }

    private ProblemDetail problemDetail(HttpStatus status, String detail, String errorCode) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(status, detail);
        problemDetail.setProperty("timestamp", Instant.now());
        if (properties.exposeErrorCodes()) {
            problemDetail.setType(URI.create(properties.buildErrorTypeUri(errorCode)));
            problemDetail.setProperty("errorCode", errorCode);
        }
        tracerProvider.ifAvailable(tracer -> {
            var span = tracer.currentSpan();
            if (span != null) {
                problemDetail.setProperty("traceId", span.context().traceId());
                problemDetail.setProperty("spanId", span.context().spanId());
            }
        });
        return problemDetail;
    }

    private Map<String, String> redact(Map<String, String> fieldErrors) {
        return fieldErrors.entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey,
                        e -> properties.isSensitiveField(e.getKey()) ? "[REDACTED]" : e.getValue()));
    }

    /** Preserva el MDC del caller en vez de limpiarlo — mismo patrón que MdcCorrelationIdFilter del core. */
    private void logWithMdcPreserved(Runnable logStatement) {
        if (!properties.shouldLogErrors()) {
            return;
        }
        Map<String, String> previous = MDC.getCopyOfContextMap();
        try {
            logStatement.run();
        } finally {
            if (previous != null) {
                MDC.setContextMap(previous);
            }
        }
    }
}
