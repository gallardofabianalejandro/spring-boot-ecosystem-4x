package ${package}.api.error;

import ${package}.api.request.SampleItemRequest;
import ${package}.domain.exception.SampleItemAlreadyExistsException;
import ${package}.domain.exception.SampleItemNotFoundException;
import com.nacionservicios.emv.errorhandling.catalog.DomainErrorCatalog.Entry;
import com.nacionservicios.emv.errorhandling.catalog.DomainErrorCatalog.GrpcCode;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import java.util.Comparator;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Errores del ejemplo para GraphQL y gRPC: el mismo codigo de negocio que REST (SAMPLE_ITEM_NOT_FOUND, ...) y su status
 * en cada protocolo. Las excepciones del dominio no llevan codigo; la traduccion vive aca, en el borde.
 */
public final class SampleItemErrors {

    private static final int HTTP_NOT_FOUND = 404;
    private static final int HTTP_CONFLICT = 409;
    private static final int HTTP_UNPROCESSABLE = 422;
    private static final String VALIDATION_ERROR = "VALIDATION_ERROR";

    private SampleItemErrors() {
    }

    public static Optional<Entry> resolve(Throwable error) {
        return switch (error) {
            case SampleItemNotFoundException e ->
                    Optional.of(new Entry("SAMPLE_ITEM_NOT_FOUND", e.getMessage(), HTTP_NOT_FOUND, GrpcCode.NOT_FOUND));
            case SampleItemAlreadyExistsException e ->
                    Optional.of(new Entry(
                            "SAMPLE_ITEM_ALREADY_EXISTS", e.getMessage(), HTTP_CONFLICT, GrpcCode.ALREADY_EXISTS));
            case ConstraintViolationException e ->
                    Optional.of(new Entry(VALIDATION_ERROR, describe(e), HTTP_UNPROCESSABLE, GrpcCode.INVALID_ARGUMENT));
            case IllegalArgumentException e ->
                    Optional.of(new Entry(
                            VALIDATION_ERROR, e.getMessage(), HTTP_UNPROCESSABLE, GrpcCode.INVALID_ARGUMENT));
            default -> Optional.empty();
        };
    }

    /** Aplica al cuerpo las mismas reglas de formato que valida REST con @Valid. */
    public static SampleItemRequest validated(Validator validator, SampleItemRequest request) {
        var violations = validator.validate(request);
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }
        return request;
    }

    private static String describe(ConstraintViolationException error) {
        return error.getConstraintViolations().stream()
                .sorted(Comparator.comparing((ConstraintViolation<?> v) -> v.getPropertyPath().toString()))
                .map(v -> v.getPropertyPath() + ": " + v.getMessage())
                .collect(Collectors.joining("; "));
    }
}
