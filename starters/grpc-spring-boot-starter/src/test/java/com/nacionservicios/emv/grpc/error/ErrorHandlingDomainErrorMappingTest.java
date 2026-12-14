package com.nacionservicios.emv.grpc.error;

import com.nacionservicios.emv.errorhandling.catalog.DomainErrorCatalog;
import com.nacionservicios.emv.errorhandling.domain.BusinessException;
import com.nacionservicios.emv.errorhandling.domain.DependencyUnavailableException;
import io.grpc.Status;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ErrorHandlingDomainErrorMappingTest {

    private final ErrorHandlingDomainErrorMapping mapping = new ErrorHandlingDomainErrorMapping();

    @Test
    void map_whenDomainException_thenDelegatesToCatalogTable() {
        var mapped = mapping.map(BusinessException.customerNotFound("x")).orElseThrow();

        assertThat(mapped.code()).isEqualTo(Status.Code.NOT_FOUND);
        assertThat(mapped.reason()).isEqualTo("CUSTOMER_NOT_FOUND");
    }

    @Test
    void catalogGrpcCodes_haveSameNamesAsGrpcStatusCodes() {
        for (var code : DomainErrorCatalog.GrpcCode.values()) {
            assertThat(Status.Code.valueOf(code.name()).value()).isEqualTo(code.number());
        }
    }

    @Test
    void map_whenDependencyUnavailable_thenUnavailable() {
        var mapped = mapping.map(DependencyUnavailableException.of("pagos", null)).orElseThrow();

        assertThat(mapped.code()).isEqualTo(Status.Code.UNAVAILABLE);
        assertThat(mapped.reason()).isEqualTo("DEPENDENCY_UNAVAILABLE");
    }

    @Test
    void map_whenNotADomainException_thenEmpty() {
        assertThat(mapping.map(new RuntimeException("x"))).isEmpty();
        assertThat(mapping.map(BusinessException.customerNotFound("x"))).isPresent();
    }
}
