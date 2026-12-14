package ${package}.api.graphql;

import ${package}.api.error.SampleItemErrors;
import ${package}.api.request.SampleItemRequest;
import ${package}.api.response.SampleItemResponse;
import ${package}.application.dto.SampleItemDto;
import ${package}.domain.exception.SampleItemAlreadyExistsException;
import ${package}.domain.exception.SampleItemNotFoundException;
import ${package}.domain.model.SampleItem;
import ${package}.domain.port.in.CreateSampleItemUseCase;
import ${package}.domain.port.in.GetSampleItemUseCase;
import ${package}.domain.port.in.ListSampleItemsUseCase;
import com.nacionservicios.emv.core.paging.PageResponse;
import com.nacionservicios.emv.errorhandling.catalog.DomainErrorCatalog;
import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetchingEnvironment;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import java.util.Map;
import java.util.UUID;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.GraphQlExceptionHandler;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.stereotype.Controller;

/**
 * Adaptador GraphQL del ejemplo: llama a los mismos casos de uso que REST. Solo traduce; las reglas del negocio viven
 * en el dominio. Reemplazar junto con el resto del ejemplo.
 */
@Controller
public class SampleItemGraphQlController {

    private static final int MAX_PAGE_SIZE = 100;

    private final CreateSampleItemUseCase createUseCase;
    private final GetSampleItemUseCase getUseCase;
    private final ListSampleItemsUseCase listUseCase;
    private final Validator validator;

    public SampleItemGraphQlController(CreateSampleItemUseCase createUseCase, GetSampleItemUseCase getUseCase,
            ListSampleItemsUseCase listUseCase, Validator validator) {
        this.createUseCase = createUseCase;
        this.getUseCase = getUseCase;
        this.listUseCase = listUseCase;
        this.validator = validator;
    }

    @QueryMapping
    public PageResponse<SampleItemResponse> sampleItems(@Argument int page, @Argument int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("page debe ser >= 0 y size entre 1 y " + MAX_PAGE_SIZE);
        }
        var result = listUseCase.list(page, size);
        return PageResponse.of(
                result.content().stream().map(SampleItemGraphQlController::toResponse).toList(), result.page(),
                result.size(), result.totalElements());
    }

    @QueryMapping
    public SampleItemResponse sampleItem(@Argument UUID id) {
        return toResponse(getUseCase.getById(id));
    }

    @MutationMapping
    public SampleItemResponse createSampleItem(@Argument SampleItemRequest input) {
        return toResponse(createUseCase.create(SampleItemErrors.validated(validator, input).toData()));
    }

    /** Errores del ejemplo con el mismo codigo de negocio que REST; el resto lo resuelve el starter (INTERNAL generico). */
    @GraphQlExceptionHandler({SampleItemNotFoundException.class, SampleItemAlreadyExistsException.class,
        ConstraintViolationException.class, IllegalArgumentException.class})
    GraphQLError onError(RuntimeException error, DataFetchingEnvironment env) {
        var entry = SampleItemErrors.resolve(error).orElseGet(DomainErrorCatalog::unexpected);
        var type = entry.httpStatus() == 404 ? ErrorType.NOT_FOUND : ErrorType.BAD_REQUEST;
        return GraphqlErrorBuilder.newError(env)
                .errorType(type)
                .message(entry.message())
                .extensions(Map.of("code", entry.code()))
                .build();
    }

    private static SampleItemResponse toResponse(SampleItem item) {
        return SampleItemResponse.from(SampleItemDto.from(item));
    }
}
