package com.nacionservicios.emv.errorhandling.catalog;

import com.nacionservicios.emv.errorhandling.catalog.DomainErrorCatalog.GrpcCode;
import com.nacionservicios.emv.errorhandling.domain.BadRequestException;
import com.nacionservicios.emv.errorhandling.domain.BusinessException;
import com.nacionservicios.emv.errorhandling.domain.DependencyUnavailableException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class DomainErrorCatalogTest {

    @Test
    void resolve_whenIdempotencyKeyReusedWithOtherBody_thenUnprocessable422() {
        var entry = DomainErrorCatalog.resolve(new com.nacionservicios.emv.core.idempotency.IdempotencyConflictException("k1")).orElseThrow();

        assertThat(entry.code()).isEqualTo("IDEMPOTENCY_KEY_REUSED");
        assertThat(entry.httpStatus()).isEqualTo(422);
        assertThat(entry.grpcCode()).isEqualTo(GrpcCode.INVALID_ARGUMENT);
    }

    @Test
    void resolve_whenRequestInProgress_thenConflict409() {
        var entry = DomainErrorCatalog.resolve(new com.nacionservicios.emv.core.idempotency.RequestInProgressException("k1")).orElseThrow();

        assertThat(entry.code()).isEqualTo("REQUEST_IN_PROGRESS");
        assertThat(entry.httpStatus()).isEqualTo(409);
        assertThat(entry.grpcCode()).isEqualTo(GrpcCode.ALREADY_EXISTS);
    }

    @Test
    void resolve_whenIdempotencyKeyMissing_thenBadRequest400() {
        var entry = DomainErrorCatalog.resolve(new com.nacionservicios.emv.core.idempotency.MissingIdempotencyKeyException("Idempotency-Key")).orElseThrow();

        assertThat(entry.code()).isEqualTo("IDEMPOTENCY_KEY_MISSING");
        assertThat(entry.httpStatus()).isEqualTo(400);
        assertThat(entry.grpcCode()).isEqualTo(GrpcCode.INVALID_ARGUMENT);
    }

    @Test
    void resolve_whenDomainException_thenCodeMessageHttpAndGrpc() {
        var entry = DomainErrorCatalog.resolve(BusinessException.customerNotFound("cliente 7")).orElseThrow();

        assertThat(entry.code()).isEqualTo("CUSTOMER_NOT_FOUND");
        assertThat(entry.message()).isEqualTo("cliente 7");
        assertThat(entry.httpStatus()).isEqualTo(404);
        assertThat(entry.grpcCode()).isEqualTo(GrpcCode.NOT_FOUND);
    }

    @Test
    void resolve_whenDependencyUnavailable_thenUnavailable() {
        var entry = DomainErrorCatalog.resolve(DependencyUnavailableException.of("pagos", null)).orElseThrow();

        assertThat(entry.httpStatus()).isEqualTo(503);
        assertThat(entry.grpcCode()).isEqualTo(GrpcCode.UNAVAILABLE);
    }

    @Test
    void resolve_whenBadRequest_thenInvalidArgument() {
        var entry = DomainErrorCatalog.resolve(BadRequestException.of("rango")).orElseThrow();

        assertThat(entry.grpcCode()).isEqualTo(GrpcCode.INVALID_ARGUMENT);
    }

    @Test
    void resolve_whenNotDomain_thenEmpty() {
        assertThat(DomainErrorCatalog.resolve(new IllegalStateException("x"))).isEmpty();
    }

    @Test
    void unexpected_thenGenericInternalWithoutDetail() {
        var entry = DomainErrorCatalog.unexpected();

        assertThat(entry.code()).isEqualTo("INTERNAL_SERVER_ERROR");
        assertThat(entry.httpStatus()).isEqualTo(500);
        assertThat(entry.grpcCode()).isEqualTo(GrpcCode.INTERNAL);
        assertThat(entry.message()).isEqualTo("Error interno inesperado");
    }

    @ParameterizedTest
    @CsvSource({"400,INVALID_ARGUMENT", "422,INVALID_ARGUMENT", "401,UNAUTHENTICATED", "403,PERMISSION_DENIED",
            "404,NOT_FOUND", "409,ALREADY_EXISTS", "429,RESOURCE_EXHAUSTED", "412,FAILED_PRECONDITION",
            "501,UNIMPLEMENTED", "503,UNAVAILABLE", "504,DEADLINE_EXCEEDED", "500,INTERNAL", "502,INTERNAL"})
    void grpcFromHttp_thenMapsStatus(int http, GrpcCode expected) {
        assertThat(DomainErrorCatalog.grpcFromHttp(http)).isEqualTo(expected);
    }

    @Test
    void grpcCode_thenNumbersMatchGrpcSpec() {
        assertThat(GrpcCode.INVALID_ARGUMENT.number()).isEqualTo(3);
        assertThat(GrpcCode.NOT_FOUND.number()).isEqualTo(5);
        assertThat(GrpcCode.UNAVAILABLE.number()).isEqualTo(14);
        assertThat(GrpcCode.UNAUTHENTICATED.number()).isEqualTo(16);
    }
}
