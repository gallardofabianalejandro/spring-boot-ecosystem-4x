package com.nacionservicios.emv.jwt.token;

import java.time.Instant;
import java.util.List;

/** Claims ya validados de un token propio. */
public record TokenClaims(String subject, List<String> roles, TokenType type, Instant expiresAt) {
}
