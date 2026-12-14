package com.nacionservicios.emv.graphql.error;

import com.nacionservicios.emv.errorhandling.domain.BadRequestException;
import com.nacionservicios.emv.errorhandling.domain.BusinessException;
import com.nacionservicios.emv.errorhandling.domain.DependencyUnavailableException;
import com.nacionservicios.emv.errorhandling.domain.ValidationException;
import graphql.GraphQLContext;
import graphql.GraphQLError;
import graphql.schema.DataFetchingEnvironment;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.slf4j.MDC;
import org.springframework.graphql.execution.ErrorType;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DomainExceptionResolverTest {

    private final DomainExceptionResolver resolver = new DomainExceptionResolver();

    @AfterEach
    void cleanMdc() {
        MDC.clear();
    }

    @Test
    void resolve_whenBusinessException_thenExtensionsCodeAndNotFound() {
        GraphQLError error = resolveOne(BusinessException.customerNotFound("cliente 7"), env(Map.of()));

        assertThat(error.getMessage()).isEqualTo("cliente 7");
        assertThat(error.getExtensions()).containsEntry("code", "CUSTOMER_NOT_FOUND");
        assertThat(error.getErrorType()).isEqualTo(ErrorType.NOT_FOUND);
    }

    @Test
    void resolve_whenBadRequest_thenBadRequestClassification() {
        GraphQLError error = resolveOne(BadRequestException.of("rango"), env(Map.of()));

        assertThat(error.getExtensions()).containsEntry("code", "BAD_REQUEST");
        assertThat(error.getErrorType()).isEqualTo(ErrorType.BAD_REQUEST);
    }

    @Test
    void resolve_whenValidationException_thenValidationCode() {
        var ex = ValidationException.builder()
                .errorCode(com.nacionservicios.emv.errorhandling.errors.CommonErrorCodes.VALIDATION_ERROR)
                .build();

        GraphQLError error = resolveOne(ex, env(Map.of()));

        assertThat(error.getExtensions()).containsEntry("code", "VALIDATION_ERROR");
        assertThat(error.getErrorType()).isEqualTo(ErrorType.BAD_REQUEST);
    }

    @Test
    void resolve_whenUnauthorizedAndForbidden_thenMatchingClassification() {
        var unauthorized = BusinessException.builder()
                .errorCode(com.nacionservicios.emv.errorhandling.errors.CommonErrorCodes.UNAUTHORIZED).build();
        var forbidden = BusinessException.builder()
                .errorCode(com.nacionservicios.emv.errorhandling.errors.CommonErrorCodes.FORBIDDEN).build();

        assertThat(resolveOne(unauthorized, env(Map.of())).getErrorType()).isEqualTo(ErrorType.UNAUTHORIZED);
        assertThat(resolveOne(forbidden, env(Map.of())).getErrorType()).isEqualTo(ErrorType.FORBIDDEN);
    }

    @Test
    void resolve_whenDependencyUnavailable_thenInternalClassificationWithContractCode() {
        GraphQLError error = resolveOne(DependencyUnavailableException.of("pagos", null), env(Map.of()));

        assertThat(error.getExtensions()).containsEntry("code", "DEPENDENCY_UNAVAILABLE");
        assertThat(error.getErrorType()).isEqualTo(ErrorType.INTERNAL_ERROR);
    }

    @Test
    void resolve_whenUnmappedException_thenGenericMessageAndCorrelationId() {
        var ex = new IllegalStateException("password=secreto en jdbc://interno");

        GraphQLError error = resolveOne(ex, env(Map.of("correlationId", "abc-123")));

        assertThat(error.getMessage()).isEqualTo("Error interno inesperado").doesNotContain("secreto");
        assertThat(error.getErrorType()).isEqualTo(ErrorType.INTERNAL_ERROR);
        assertThat(error.getExtensions())
                .containsEntry("code", "INTERNAL_SERVER_ERROR")
                .containsEntry("correlationId", "abc-123")
                .doesNotContainKey("classification");
    }

    @Test
    void resolve_whenNoContextCorrelationId_thenFallsBackToMdc() {
        MDC.put("correlationId", "from-mdc");

        GraphQLError error = resolveOne(new RuntimeException("x"), env(Map.of()));

        assertThat(error.getExtensions()).containsEntry("correlationId", "from-mdc");
    }

    @Test
    void resolve_whenNoCorrelationIdAnywhere_thenNoKey() {
        GraphQLError error = resolveOne(new RuntimeException("x"), env(Map.of()));

        assertThat(error.getExtensions()).doesNotContainKey("correlationId");
    }

    @Test
    void getOrder_thenLowestPrecedence() {
        assertThat(resolver.getOrder()).isEqualTo(org.springframework.core.Ordered.LOWEST_PRECEDENCE);
    }

    private GraphQLError resolveOne(Throwable ex, DataFetchingEnvironment env) {
        List<GraphQLError> errors = resolver.resolveException(ex, env).block();
        assertThat(errors).hasSize(1);
        return errors.getFirst();
    }

    private DataFetchingEnvironment env(Map<String, Object> context) {
        DataFetchingEnvironment env = mock(DataFetchingEnvironment.class, Answers.RETURNS_DEEP_STUBS);
        when(env.getGraphQlContext()).thenReturn(GraphQLContext.newContext().putAll(context).build());
        return env;
    }
}
