package ${package}.api.grpc;

import ${package}.api.error.SampleItemErrors;
import ${package}.api.request.SampleItemRequest;
import ${package}.application.dto.SampleItemDto;
import ${package}.domain.port.in.CreateSampleItemUseCase;
import ${package}.domain.port.in.GetSampleItemUseCase;
import ${package}.domain.port.in.ListSampleItemsUseCase;
import ${package}.proto.CreateSampleItemRequest;
import ${package}.proto.GetSampleItemRequest;
import ${package}.proto.ListSampleItemsRequest;
import ${package}.proto.ListSampleItemsResponse;
import ${package}.proto.SampleItem;
import ${package}.proto.SampleItemServiceGrpc;
import io.grpc.stub.StreamObserver;
import jakarta.validation.Validator;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Adaptador gRPC del ejemplo: llama a los mismos casos de uso que REST. Solo traduce; los errores salen por las
 * excepciones y los traduce el interceptor del starter (Status + ErrorInfo). Reemplazar junto con el ejemplo.
 */
@Service
public class SampleItemGrpcService extends SampleItemServiceGrpc.SampleItemServiceImplBase {

    private static final int MAX_PAGE_SIZE = 100;

    private final CreateSampleItemUseCase createUseCase;
    private final GetSampleItemUseCase getUseCase;
    private final ListSampleItemsUseCase listUseCase;
    private final Validator validator;

    public SampleItemGrpcService(CreateSampleItemUseCase createUseCase, GetSampleItemUseCase getUseCase,
            ListSampleItemsUseCase listUseCase, Validator validator) {
        this.createUseCase = createUseCase;
        this.getUseCase = getUseCase;
        this.listUseCase = listUseCase;
        this.validator = validator;
    }

    @Override
    public void getSampleItem(GetSampleItemRequest request, StreamObserver<SampleItem> observer) {
        reply(observer, toMessage(SampleItemDto.from(getUseCase.getById(UUID.fromString(request.getId())))));
    }

    @Override
    public void listSampleItems(ListSampleItemsRequest request, StreamObserver<ListSampleItemsResponse> observer) {
        if (request.getPage() < 0 || request.getSize() < 1 || request.getSize() > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("page debe ser >= 0 y size entre 1 y " + MAX_PAGE_SIZE);
        }
        var result = listUseCase.list(request.getPage(), request.getSize());
        var response = ListSampleItemsResponse.newBuilder()
                .setPage(result.page())
                .setSize(result.size())
                .setTotalElements(result.totalElements());
        result.content().forEach(item -> response.addItems(toMessage(SampleItemDto.from(item))));
        reply(observer, response.build());
    }

    @Override
    public void createSampleItem(CreateSampleItemRequest request, StreamObserver<SampleItem> observer) {
        var body = new SampleItemRequest(
                request.getName(),
                request.hasDescription() ? request.getDescription() : null,
                request.getQuantity(),
                new BigDecimal(request.getPrice()));
        var created = createUseCase.create(SampleItemErrors.validated(validator, body).toData());
        reply(observer, toMessage(SampleItemDto.from(created)));
    }

    private static <T> void reply(StreamObserver<T> observer, T message) {
        observer.onNext(message);
        observer.onCompleted();
    }

    private static SampleItem toMessage(SampleItemDto dto) {
        var message = SampleItem.newBuilder()
                .setId(dto.id().toString())
                .setName(dto.name())
                .setQuantity(dto.quantity())
                .setPrice(dto.price().toPlainString());
        if (dto.description() != null) {
            message.setDescription(dto.description());
        }
        return message.build();
    }
}
