package com.nacionservicios.emv.grpc.error;

import com.google.protobuf.InvalidProtocolBufferException;
import com.nacionservicios.emv.errorhandling.domain.BadRequestException;
import com.nacionservicios.emv.errorhandling.domain.BusinessException;
import com.nacionservicios.emv.grpc.support.EchoService;
import com.nacionservicios.emv.grpc.support.InProcessHarness;
import com.google.rpc.ErrorInfo;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.protobuf.StatusProto;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ErrorMappingServerInterceptorTest {

    private final ErrorMappingServerInterceptor interceptor =
            new ErrorMappingServerInterceptor(List.of(new ErrorHandlingDomainErrorMapping()), null);

    private static ErrorInfo errorInfo(StatusRuntimeException e) {
        try {
            return StatusProto.fromThrowable(e).getDetails(0).unpack(ErrorInfo.class);
        } catch (InvalidProtocolBufferException ex) {
            throw new AssertionError(ex);
        }
    }

    @Test
    void interceptCall_whenDomainExceptionNotFound_thenStatusNotFoundWithErrorInfo() {
        try (var h = InProcessHarness.start(x -> {
            throw BusinessException.customerNotFound("cliente 7 no existe");
        }, interceptor)) {
            assertThatThrownBy(() -> h.call("x")).isInstanceOfSatisfying(StatusRuntimeException.class, e -> {
                assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.NOT_FOUND);
                assertThat(e.getStatus().getDescription()).isEqualTo("cliente 7 no existe");
                ErrorInfo info = errorInfo(e);
                assertThat(info.getReason()).isEqualTo("CUSTOMER_NOT_FOUND");
                assertThat(info.getDomain()).isEqualTo(EchoService.SERVICE);
            });
        }
    }

    @Test
    void interceptCall_whenBadRequest_thenInvalidArgument() {
        try (var h = InProcessHarness.start(x -> {
            throw BadRequestException.of("monto negativo");
        }, interceptor)) {
            assertThatThrownBy(() -> h.call("x")).isInstanceOfSatisfying(StatusRuntimeException.class,
                    e -> assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.INVALID_ARGUMENT));
        }
    }

    @Test
    void interceptCall_whenUnmappedException_thenInternalWithoutDetail() {
        try (var h = InProcessHarness.start(x -> {
            throw new IllegalStateException("password=hunter2 jdbc://interno");
        }, interceptor)) {
            assertThatThrownBy(() -> h.call("x")).isInstanceOfSatisfying(StatusRuntimeException.class, e -> {
                assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.INTERNAL);
                assertThat(String.valueOf(e.getStatus().getDescription())).doesNotContain("hunter2");
                assertThat(e.getMessage()).doesNotContain("hunter2");
            });
        }
    }

    @Test
    void interceptCall_whenStatusExceptionThrown_thenKeepsItsStatus() {
        try (var h = InProcessHarness.start(x -> {
            throw Status.FAILED_PRECONDITION.withDescription("estado invalido").asRuntimeException();
        }, interceptor)) {
            assertThatThrownBy(() -> h.call("x")).isInstanceOfSatisfying(StatusRuntimeException.class, e -> {
                assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.FAILED_PRECONDITION);
                assertThat(e.getStatus().getDescription()).isEqualTo("estado invalido");
            });
        }
    }

    @Test
    void interceptCall_whenDomainNameConfigured_thenUsedAsErrorInfoDomain() {
        var withDomain = new ErrorMappingServerInterceptor(List.of(new ErrorHandlingDomainErrorMapping()), "orders");
        try (var h = InProcessHarness.start(x -> {
            throw BusinessException.customerNotFound("n");
        }, withDomain)) {
            assertThatThrownBy(() -> h.call("x")).isInstanceOfSatisfying(StatusRuntimeException.class,
                    e -> assertThat(errorInfo(e).getDomain()).isEqualTo("orders"));
        }
    }
}
