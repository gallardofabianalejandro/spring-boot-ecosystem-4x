package com.nacionservicios.emv.errorhandling.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class ETagsTest {

    @Test
    void of_whenVersion_thenQuotedValue() {
        assertThat(ETags.of(3)).isEqualTo("\"3\"");
    }

    @Test
    void requireVersion_whenStrongWeakOrBare_thenSameVersion() {
        assertThat(ETags.requireVersion("\"3\"")).isEqualTo(3);
        assertThat(ETags.requireVersion(" W/\"3\" ")).isEqualTo(3);
        assertThat(ETags.requireVersion("3")).isEqualTo(3);
    }

    @Test
    void requireVersion_whenMissing_thenPreconditionRequired() {
        assertStatus(null, HttpStatus.PRECONDITION_REQUIRED);
        assertStatus("  ", HttpStatus.PRECONDITION_REQUIRED);
    }

    @Test
    void requireVersion_whenNotAVersion_thenBadRequest() {
        assertStatus("\"abc\"", HttpStatus.BAD_REQUEST);
    }

    private static void assertStatus(String ifMatch, HttpStatus expected) {
        assertThatThrownBy(() -> ETags.requireVersion(ifMatch))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(expected));
    }
}
