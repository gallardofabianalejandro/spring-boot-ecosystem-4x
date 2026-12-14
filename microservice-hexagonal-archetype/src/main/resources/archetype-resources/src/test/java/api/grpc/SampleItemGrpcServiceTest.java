#set( $caps = ",${capabilities}," )
#set( $caps = $caps.replace(",rabbitmq,", ",jms,") )
#set( $withJwt = $caps.contains(",jwt-auth,") || $caps.contains(",oidc-auth,") || $caps.contains(",jwt-resource,") )
package ${package}.api.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ${package}.domain.exception.SampleItemAlreadyExistsException;
import ${package}.domain.exception.SampleItemNotFoundException;
import ${package}.domain.model.Paged;
import ${package}.domain.model.SampleItem;
import ${package}.domain.model.SampleItemData;
import ${package}.domain.port.in.CreateSampleItemUseCase;
import ${package}.domain.port.in.GetSampleItemUseCase;
import ${package}.domain.port.in.ListSampleItemsUseCase;
import ${package}.proto.CreateSampleItemRequest;
import ${package}.proto.GetSampleItemRequest;
import ${package}.proto.ListSampleItemsRequest;
import ${package}.proto.SampleItemServiceGrpc;
import com.nacionservicios.emv.grpc.error.ErrorMappingServerInterceptor;
#if( $withJwt )
import com.nacionservicios.emv.grpc.security.JwtServerInterceptor;
#end
import com.google.protobuf.InvalidProtocolBufferException;
import com.google.rpc.ErrorInfo;
import io.grpc.ManagedChannel;
#if( $withJwt )
import io.grpc.Metadata;
#end
import io.grpc.Server;
import io.grpc.ServerInterceptor;
import io.grpc.ServerInterceptors;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.protobuf.StatusProto;
#if( $withJwt )
import io.grpc.stub.MetadataUtils;
#end
import jakarta.validation.Validation;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
#if( $withJwt )
import java.util.Map;
#end
import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
#if( $withJwt )
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
#end
import org.mockito.Mockito;

/** Servidor y canal en proceso (sin red): el servicio real con los interceptores del starter y los casos de uso simulados. */
class SampleItemGrpcServiceTest {

    private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
#if( $withJwt )
    private static final String TOKEN = "token-valido";
#end

    private final CreateSampleItemUseCase createUseCase = Mockito.mock(CreateSampleItemUseCase.class);
    private final GetSampleItemUseCase getUseCase = Mockito.mock(GetSampleItemUseCase.class);
    private final ListSampleItemsUseCase listUseCase = Mockito.mock(ListSampleItemsUseCase.class);

    private Server server;
    private ManagedChannel channel;
    private SampleItemServiceGrpc.SampleItemServiceBlockingStub client;

    @BeforeEach
    void startServer() throws Exception {
        var service = new SampleItemGrpcService(
                createUseCase, getUseCase, listUseCase, Validation.buildDefaultValidatorFactory().getValidator());
        var interceptors = new ArrayList<ServerInterceptor>();
        interceptors.add(new ErrorMappingServerInterceptor(List.of(new SampleItemGrpcErrorMapping()), "sampleitem"));
#if( $withJwt )
        interceptors.add(new JwtServerInterceptor(decoder(), List.of(), Map.of()));
#end
        var name = "sample-item-grpc-" + UUID.randomUUID();
        server = InProcessServerBuilder.forName(name)
                .directExecutor()
                .addService(ServerInterceptors.interceptForward(service, interceptors))
                .build()
                .start();
        channel = InProcessChannelBuilder.forName(name).directExecutor().build();
        var stub = SampleItemServiceGrpc.newBlockingStub(channel);
#if( $withJwt )
        client = stub.withInterceptors(MetadataUtils.newAttachHeadersInterceptor(bearer(TOKEN)));
#else
        client = stub;
#end
    }

    @AfterEach
    void stopServer() {
        channel.shutdownNow();
        server.shutdownNow();
    }

#if( $withJwt )
    private static JwtDecoder decoder() {
        JwtDecoder decoder = Mockito.mock(JwtDecoder.class);
        when(decoder.decode(TOKEN)).thenReturn(
                Jwt.withTokenValue(TOKEN).header("alg", "HS256").subject("ana").claim("scope", "read").build());
        when(decoder.decode("token-vencido")).thenThrow(new BadJwtException("vencido"));
        return decoder;
    }

    private static Metadata bearer(String token) {
        var metadata = new Metadata();
        metadata.put(Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER), "Bearer " + token);
        return metadata;
    }

#end
    private static SampleItem item(String name) {
        return new SampleItem(ID, name, "desc", 3, new BigDecimal("12.50"));
    }

    private static CreateSampleItemRequest.Builder createRequest(String name) {
        return CreateSampleItemRequest.newBuilder().setName(name).setDescription("desc").setQuantity(3).setPrice("12.5");
    }

    private static ErrorInfo errorInfo(StatusRuntimeException error) {
        try {
            return Objects.requireNonNull(StatusProto.fromThrowable(error)).getDetails(0).unpack(ErrorInfo.class);
        } catch (InvalidProtocolBufferException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void getSampleItem_whenExists_thenReturnsMessage() {
        when(getUseCase.getById(ID)).thenReturn(item("ejemplo"));

        var response = client.getSampleItem(GetSampleItemRequest.newBuilder().setId(ID.toString()).build());

        assertThat(response.getName()).isEqualTo("ejemplo");
        assertThat(response.getPrice()).isEqualTo("12.50");
        assertThat(response.hasDescription()).isTrue();
    }

    @Test
    void getSampleItem_whenNotFound_thenNotFoundWithBusinessReason() {
        when(getUseCase.getById(ID)).thenThrow(new SampleItemNotFoundException(ID));

        assertThatThrownBy(() -> client.getSampleItem(GetSampleItemRequest.newBuilder().setId(ID.toString()).build()))
                .isInstanceOfSatisfying(StatusRuntimeException.class, e -> {
                    assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.NOT_FOUND);
                    assertThat(errorInfo(e).getReason()).isEqualTo("SAMPLE_ITEM_NOT_FOUND");
                    assertThat(errorInfo(e).getDomain()).isEqualTo("sampleitem");
                });
    }

    @Test
    void getSampleItem_whenIdIsNotAUuid_thenInvalidArgument() {
        assertThatThrownBy(() -> client.getSampleItem(GetSampleItemRequest.newBuilder().setId("no-es-uuid").build()))
                .isInstanceOfSatisfying(StatusRuntimeException.class,
                        e -> assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.INVALID_ARGUMENT));
        verifyNoInteractions(getUseCase);
    }

    @Test
    void listSampleItems_whenValidPage_thenReturnsItemsAndMetadata() {
        when(listUseCase.list(0, 20)).thenReturn(new Paged<>(List.of(item("a"), item("b")), 0, 20, 2));

        var response = client.listSampleItems(ListSampleItemsRequest.newBuilder().setPage(0).setSize(20).build());

        assertThat(response.getItemsList()).extracting(m -> m.getName()).containsExactly("a", "b");
        assertThat(response.getTotalElements()).isEqualTo(2);
    }

    @Test
    void listSampleItems_whenSizeAboveLimit_thenInvalidArgumentAndNoUseCaseCall() {
        assertThatThrownBy(() -> client.listSampleItems(ListSampleItemsRequest.newBuilder().setSize(101).build()))
                .isInstanceOfSatisfying(StatusRuntimeException.class, e -> {
                    assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.INVALID_ARGUMENT);
                    assertThat(errorInfo(e).getReason()).isEqualTo("VALIDATION_ERROR");
                });
        verifyNoInteractions(listUseCase);
    }

    @Test
    void createSampleItem_whenValidRequest_thenReturnsCreated() {
        when(createUseCase.create(any(SampleItemData.class))).thenReturn(item("nuevo"));

        assertThat(client.createSampleItem(createRequest("nuevo").build()).getName()).isEqualTo("nuevo");
    }

    @Test
    void createSampleItem_whenNameBlank_thenInvalidArgumentAndNoUseCaseCall() {
        assertThatThrownBy(() -> client.createSampleItem(createRequest("").build()))
                .isInstanceOfSatisfying(StatusRuntimeException.class, e -> {
                    assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.INVALID_ARGUMENT);
                    assertThat(errorInfo(e).getReason()).isEqualTo("VALIDATION_ERROR");
                });
        verifyNoInteractions(createUseCase);
    }

    @Test
    void createSampleItem_whenNameAlreadyExists_thenAlreadyExistsWithBusinessReason() {
        when(createUseCase.create(any(SampleItemData.class))).thenThrow(new SampleItemAlreadyExistsException("nuevo"));

        assertThatThrownBy(() -> client.createSampleItem(createRequest("nuevo").build()))
                .isInstanceOfSatisfying(StatusRuntimeException.class, e -> {
                    assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.ALREADY_EXISTS);
                    assertThat(errorInfo(e).getReason()).isEqualTo("SAMPLE_ITEM_ALREADY_EXISTS");
                });
    }

    @Test
    void getSampleItem_whenUnexpectedFailure_thenInternalWithoutDetail() {
        when(getUseCase.getById(ID)).thenThrow(new IllegalStateException("jdbc://interno password=secreto"));

        assertThatThrownBy(() -> client.getSampleItem(GetSampleItemRequest.newBuilder().setId(ID.toString()).build()))
                .isInstanceOfSatisfying(StatusRuntimeException.class, e -> {
                    assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.INTERNAL);
                    assertThat(String.valueOf(e.getStatus().getDescription())).doesNotContain("secreto");
                });
    }
#if( $withJwt )

    @Test
    void getSampleItem_whenNoToken_thenUnauthenticated() {
        var anonymous = SampleItemServiceGrpc.newBlockingStub(channel);

        assertThatThrownBy(() -> anonymous.getSampleItem(GetSampleItemRequest.newBuilder().setId(ID.toString()).build()))
                .isInstanceOfSatisfying(StatusRuntimeException.class,
                        e -> assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.UNAUTHENTICATED));
        verifyNoInteractions(getUseCase);
    }

    @Test
    void getSampleItem_whenTokenExpired_thenUnauthenticated() {
        var expired = SampleItemServiceGrpc.newBlockingStub(channel)
                .withInterceptors(MetadataUtils.newAttachHeadersInterceptor(bearer("token-vencido")));

        assertThatThrownBy(() -> expired.getSampleItem(GetSampleItemRequest.newBuilder().setId(ID.toString()).build()))
                .isInstanceOfSatisfying(StatusRuntimeException.class,
                        e -> assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.UNAUTHENTICATED));
        verifyNoInteractions(getUseCase);
    }
#end
}
