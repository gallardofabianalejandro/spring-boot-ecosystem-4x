package com.nacionservicios.emv.grpc.interceptor;

import com.nacionservicios.emv.grpc.context.GrpcCallerContext;
import com.nacionservicios.emv.grpc.context.GrpcIdempotency;
import com.nacionservicios.emv.grpc.support.InProcessHarness;
import io.grpc.Metadata;
import io.grpc.stub.MetadataUtils;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class IdempotencyKeyServerInterceptorTest {

    @Test
    void key_isLowerCaseHttpHeaderName() {
        assertThat(GrpcIdempotency.KEY.originalName()).isEqualTo("idempotency-key");
    }

    @Test
    void read_whenMetadataHasKey_thenReturnsTrimmedValue() {
        var md = new Metadata();
        md.put(GrpcIdempotency.KEY, " abc-1 ");

        assertThat(GrpcIdempotency.read(md)).contains("abc-1");
        assertThat(GrpcIdempotency.read(new Metadata())).isEmpty();
    }

    @Test
    void interceptCall_whenHeaderPresent_thenHandlerSeesKey() {
        try (var h = InProcessHarness.start(
                ignored -> GrpcCallerContext.idempotencyKey().orElse("none"), new IdempotencyKeyServerInterceptor())) {
            var md = new Metadata();
            md.put(GrpcIdempotency.KEY, "pago-123");

            assertThat(h.call("x", MetadataUtils.newAttachHeadersInterceptor(md))).isEqualTo("pago-123");
            assertThat(h.call("x")).isEqualTo("none");
        }
    }
}
