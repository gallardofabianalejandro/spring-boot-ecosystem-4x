package com.nacionservicios.emv.ai.redaction;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RedactionServiceTest {

    private final RedactionService service = new RedactionService();

    @Test
    void redact_whenValidPan_thenMasked() {
        assertThat(service.redact("pago con 4111 1111 1111 1111 rechazado")).isEqualTo("pago con [PAN] rechazado");
        assertThat(service.redact("tarjeta 4111111111111111")).isEqualTo("tarjeta [PAN]");
        assertThat(service.redact("tarjeta 4111-1111-1111-1111.")).isEqualTo("tarjeta [PAN].");
    }

    @Test
    void redact_whenDigitsFailLuhn_thenKept() {
        assertThat(service.redact("orden 1234567890123456 procesada")).isEqualTo("orden 1234567890123456 procesada");
    }

    @Test
    void redact_whenEmail_thenMasked() {
        assertThat(service.redact("escribir a juan.perez@banco.com.ar ya")).isEqualTo("escribir a [EMAIL] ya");
    }

    @Test
    void redact_whenCbuOrCuit_thenMasked() {
        assertThat(service.redact("cbu 0110599520000012345678 ok")).isEqualTo("cbu [CBU] ok");
        assertThat(service.redact("cuit 20-12345678-6 y 30712345678")).isEqualTo("cuit [CUIT] y [CUIT]");
    }

    @Test
    void redact_whenNullOrBlank_thenReturnedAsIs() {
        assertThat(service.redact(null)).isNull();
        assertThat(service.redact("")).isEmpty();
        assertThat(service.redact("sin datos sensibles")).isEqualTo("sin datos sensibles");
    }
}
