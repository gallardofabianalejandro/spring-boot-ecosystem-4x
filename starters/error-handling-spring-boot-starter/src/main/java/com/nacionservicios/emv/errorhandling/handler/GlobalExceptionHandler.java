package com.nacionservicios.emv.errorhandling.handler;

import com.nacionservicios.emv.core.idempotency.IdempotencyConflictException;
import com.nacionservicios.emv.core.idempotency.MissingIdempotencyKeyException;
import com.nacionservicios.emv.core.idempotency.RequestInProgressException;
import com.nacionservicios.emv.errorhandling.autoconfigure.ErrorHandlingProperties;
import com.nacionservicios.emv.errorhandling.errors.CommonErrorCodes;
import com.nacionservicios.emv.errorhandling.domain.BaseDomainException;
import com.nacionservicios.emv.errorhandling.domain.DependencyUnavailableException;
import com.nacionservicios.emv.errorhandling.web.ProblemFactory;
import com.nacionservicios.emv.errorhandling.domain.ValidationException;
import io.micrometer.tracing.Tracer;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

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

    @ExceptionHandler(DependencyUnavailableException.class)
    public ResponseEntity<ProblemDetail> handleDependencyUnavailable(DependencyUnavailableException ex) {
        ProblemDetail body = problemDetail(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage(), ex.errorCode().code());
        logWithMdcPreserved(() -> log.warn("Dependencia no disponible: {}", ex.dependency(), ex));
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .header(HttpHeaders.RETRY_AFTER, ProblemFactory.RETRY_AFTER_SECONDS)
                .body(body);
    }

    @ExceptionHandler(IdempotencyConflictException.class)
    public ResponseEntity<ProblemDetail> handleIdempotencyConflict(IdempotencyConflictException ex) {
        var errorCode = CommonErrorCodes.IDEMPOTENCY_KEY_REUSED;
        logWithMdcPreserved(() -> log.warn("Clave de idempotencia reutilizada con otro contenido"));
        return ResponseEntity.status(errorCode.httpStatus())
                .body(problemDetail(errorCode.httpStatus(), ex.getMessage(), errorCode.code()));
    }

    @ExceptionHandler(MissingIdempotencyKeyException.class)
    public ResponseEntity<ProblemDetail> handleMissingIdempotencyKey(MissingIdempotencyKeyException ex) {
        var errorCode = CommonErrorCodes.IDEMPOTENCY_KEY_MISSING;
        logWithMdcPreserved(() -> log.warn("Falta la clave de idempotencia"));
        return ResponseEntity.status(errorCode.httpStatus())
                .body(problemDetail(errorCode.httpStatus(), ex.getMessage(), errorCode.code()));
    }

    @ExceptionHandler(RequestInProgressException.class)
    public ResponseEntity<ProblemDetail> handleRequestInProgress(RequestInProgressException ex) {
        var errorCode = CommonErrorCodes.REQUEST_IN_PROGRESS;
        logWithMdcPreserved(() -> log.warn("Solicitud en curso con la misma clave de idempotencia"));
        return ResponseEntity.status(errorCode.httpStatus())
                .header(HttpHeaders.RETRY_AFTER, ProblemFactory.RETRY_AFTER_SECONDS)
                .body(problemDetail(errorCode.httpStatus(), ex.getMessage(), errorCode.code()));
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

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ProblemDetail> handleUnreadableBody(HttpMessageNotReadableException ex) {
        logWithMdcPreserved(() -> log.warn("Cuerpo de la peticion ilegible: {}", ex.getClass().getSimpleName()));
        return badRequest("El cuerpo de la peticion no se pudo leer");
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ProblemDetail> handleMissingParameter(MissingServletRequestParameterException ex) {
        logWithMdcPreserved(() -> log.warn("Falta el parametro {}", ex.getParameterName()));
        return badRequest("Falta el parametro obligatorio '" + ex.getParameterName() + "'");
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ProblemDetail> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        logWithMdcPreserved(() -> log.warn("Tipo invalido en el parametro {}", ex.getName()));
        return badRequest("El parametro '" + ex.getName() + "' tiene un valor invalido");
    }

    private ResponseEntity<ProblemDetail> badRequest(String detail) {
        ProblemDetail body = problemDetail(HttpStatus.BAD_REQUEST, detail, "BAD_REQUEST");
        return ResponseEntity.badRequest().body(body);
    }

    /**
     * Ultimo recurso. Si el cliente es un navegador (Accept text/html) se relanza para que Boot muestre su pagina de error;
     * las excepciones de Spring MVC con status propio (404, 405, 415...) conservan ese status en vez de volverse 500.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleGenericException(Exception ex, HttpServletRequest request) throws Exception {
        if (prefersHtml(request)) {
            throw ex;
        }
        if (ex instanceof ErrorResponse errorResponse && errorResponse.getStatusCode().is4xxClientError()) {
            int status = errorResponse.getStatusCode().value();
            String code = status == 404 ? "RESOURCE_NOT_FOUND" : "HTTP_" + status;
            ProblemDetail body = problemDetail(HttpStatus.valueOf(status), errorResponse.getBody().getDetail(), code);
            logWithMdcPreserved(() -> log.warn("Peticion rechazada ({}): {}", status, ex.getClass().getSimpleName()));
            return ResponseEntity.status(status).body(body);
        }
        ProblemDetail body = problemDetail(HttpStatus.INTERNAL_SERVER_ERROR,
                properties.includeStackTrace() ? ex.getMessage() : "Error interno inesperado",
                "INTERNAL_SERVER_ERROR");
        if (properties.includeCause() && ex.getCause() != null) {
            body.setProperty("cause", ex.getCause().getMessage());
        }
        logWithMdcPreserved(() -> log.error("Unhandled exception", ex));
        return ResponseEntity.internalServerError().body(body);
    }

    private static boolean prefersHtml(HttpServletRequest request) {
        String accept = request.getHeader("Accept");
        if (accept == null || accept.isBlank()) {
            return false;
        }
        String lower = accept.toLowerCase(java.util.Locale.ROOT);
        int html = lower.indexOf("text/html");
        int json = lower.indexOf("application/json");
        return html >= 0 && (json < 0 || html < json);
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
