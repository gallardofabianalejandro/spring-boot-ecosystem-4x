package com.nacionservicios.emv.graphql.error;

import com.nacionservicios.emv.core.AppConstants;
import com.nacionservicios.emv.errorhandling.catalog.DomainErrorCatalog;
import com.nacionservicios.emv.errorhandling.catalog.DomainErrorCatalog.Entry;
import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetchingEnvironment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter;
import org.springframework.graphql.execution.ErrorType;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Traduce las excepciones de dominio a errores GraphQL con {@code extensions.code} igual al codigo
 * del contrato de errores REST. Todo lo demas sale como error interno generico, sin mensaje ni traza.
 * Corre ultimo para que los resolvers propios del servicio tengan prioridad.
 */
public class DomainExceptionResolver extends DataFetcherExceptionResolverAdapter implements Ordered {

    static final String CODE = "code";
    static final String CORRELATION_ID = "correlationId";

    private static final Logger log = LoggerFactory.getLogger(DomainExceptionResolver.class);

    @Override
    protected GraphQLError resolveToSingleError(Throwable ex, DataFetchingEnvironment env) {
        return DomainErrorCatalog.resolve(ex)
                .map(entry -> build(env, entry))
                .orElseGet(() -> {
                    log.error("Excepcion no controlada en GraphQL", ex);
                    return build(env, DomainErrorCatalog.unexpected());
                });
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }

    private GraphQLError build(DataFetchingEnvironment env, Entry entry) {
        Map<String, Object> extensions = new LinkedHashMap<>();
        extensions.put(CODE, entry.code());
        String correlationId = correlationId(env);
        if (correlationId != null) {
            extensions.put(CORRELATION_ID, correlationId);
        }
        return GraphqlErrorBuilder.newError(env)
                .errorType(classify(entry.httpStatus()))
                .message(entry.message())
                .extensions(extensions)
                .build();
    }

    private String correlationId(DataFetchingEnvironment env) {
        Object fromContext = env.getGraphQlContext().get(AppConstants.Mdc.CORRELATION_ID);
        return fromContext != null ? fromContext.toString() : MDC.get(AppConstants.Mdc.CORRELATION_ID);
    }

    private static ErrorType classify(int httpStatus) {
        return switch (httpStatus) {
            case 401 -> ErrorType.UNAUTHORIZED;
            case 403 -> ErrorType.FORBIDDEN;
            case 404 -> ErrorType.NOT_FOUND;
            default -> httpStatus >= 400 && httpStatus < 500 ? ErrorType.BAD_REQUEST : ErrorType.INTERNAL_ERROR;
        };
    }
}
