package com.nacionservicios.emv.jwt.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class RefreshCookieTest {

    @Test
    void of_whenToken_thenHttpOnlyStrictAndScopedToPath() {
        var cookie = RefreshCookie.of("abc", Duration.ofDays(7), "/api/auth", true).toString();

        assertThat(cookie).startsWith("refresh_token=abc;")
                .contains("Path=/api/auth", "Max-Age=604800", "Secure", "HttpOnly", "SameSite=Strict");
    }

    @Test
    void expired_whenLogout_thenEmptyWithZeroMaxAge() {
        var cookie = RefreshCookie.expired("/api/auth", false).toString();

        assertThat(cookie).startsWith("refresh_token=;").contains("Max-Age=0", "HttpOnly").doesNotContain("Secure");
    }
}
