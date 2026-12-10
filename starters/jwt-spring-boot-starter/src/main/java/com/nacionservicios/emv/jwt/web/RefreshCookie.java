package com.nacionservicios.emv.jwt.web;

import java.time.Duration;
import org.springframework.http.ResponseCookie;

/** Cookie del refresh token: HttpOnly y SameSite=Strict siempre; Secure salvo en desarrollo sin TLS. */
public final class RefreshCookie {

    public static final String NAME = "refresh_token";

    private RefreshCookie() {}

    public static ResponseCookie of(String token, Duration maxAge, String path, boolean secure) {
        return ResponseCookie.from(NAME, token)
                .httpOnly(true)
                .secure(secure)
                .sameSite("Strict")
                .path(path)
                .maxAge(maxAge)
                .build();
    }

    public static ResponseCookie expired(String path, boolean secure) {
        return of("", Duration.ZERO, path, secure);
    }
}
