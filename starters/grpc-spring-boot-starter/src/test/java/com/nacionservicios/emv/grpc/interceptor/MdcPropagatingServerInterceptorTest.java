package com.nacionservicios.emv.grpc.interceptor;

import com.nacionservicios.emv.core.AppConstants;
import io.grpc.Metadata;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class MdcPropagatingServerInterceptorTest {

    private static final Metadata.Key<String> CORRELATION_ID_KEY =
            Metadata.Key.of("x-request-id", Metadata.ASCII_STRING_MARSHALLER);

    private final MdcPropagatingServerInterceptor interceptor = new MdcPropagatingServerInterceptor();

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void interceptCall_whenMetadataHasCorrelationId_thenPutsItInMdc() {
        Metadata headers = new Metadata();
        headers.put(CORRELATION_ID_KEY, "abc-123");

        assertThat(capturedCorrelationId(headers)).isEqualTo("abc-123");
    }

    @Test
    void interceptCall_whenCorrelationIdHasUnsafeChars_thenSanitizesBeforeMdc() {
        Metadata headers = new Metadata();
        headers.put(CORRELATION_ID_KEY, "abc 123\"}{ <script>");

        assertThat(capturedCorrelationId(headers)).isEqualTo("abc123script");
    }

    @Test
    void interceptCall_whenNoCorrelationId_thenGeneratesOne() {
        String generated = capturedCorrelationId(new Metadata());

        assertThat(generated).isNotBlank();
        assertThat(generated).matches("[a-f0-9\\-]{36}");
    }

    @Test
    void interceptCall_whenCallCompletes_thenRestoresPreviousMdc() {
        MDC.put(AppConstants.Mdc.CORRELATION_ID, "previo");
        Metadata headers = new Metadata();
        headers.put(CORRELATION_ID_KEY, "nuevo");

        ServerCall.Listener<String> listener = interceptor.interceptCall(null, headers, capturingHandler(
                new AtomicReference<>()));
        listener.onComplete();

        assertThat(MDC.get(AppConstants.Mdc.CORRELATION_ID)).isEqualTo("previo");
    }

    @Test
    void interceptCall_whenCallCancelled_thenRestoresPreviousMdc() {
        MDC.put(AppConstants.Mdc.CORRELATION_ID, "previo");

        ServerCall.Listener<String> listener = interceptor.interceptCall(null, new Metadata(), capturingHandler(
                new AtomicReference<>()));
        listener.onCancel();

        assertThat(MDC.get(AppConstants.Mdc.CORRELATION_ID)).isEqualTo("previo");
    }

    private String capturedCorrelationId(Metadata headers) {
        AtomicReference<String> captured = new AtomicReference<>();
        interceptor.interceptCall(null, headers, capturingHandler(captured));
        return captured.get();
    }

    private ServerCallHandler<String, String> capturingHandler(AtomicReference<String> captured) {
        return (call, headers) -> {
            captured.set(MDC.get(AppConstants.Mdc.CORRELATION_ID));
            return new ServerCall.Listener<>() {
            };
        };
    }
}
