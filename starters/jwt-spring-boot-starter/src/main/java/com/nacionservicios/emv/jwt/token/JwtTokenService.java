package com.nacionservicios.emv.jwt.token;

import com.nacionservicios.emv.jwt.autoconfigure.JwtProperties;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Emite y valida access/refresh tokens HS256. Sin estado en memoria: dado el mismo secreto cualquier
 * instancia valida los tokens de cualquier otra, y un reinicio no invalida sesiones.
 * El reloj solo se usa al emitir (inyectable para tests); la validación de vencimiento usa el reloj del sistema.
 */
public class JwtTokenService {

    static final String CLAIM_TYPE = "typ";
    static final String CLAIM_ROLES = "roles";
    private static final int MIN_SECRET_BYTES = 32;

    private final JwtEncoder encoder;
    private final JwtDecoder decoder;
    private final String issuer;
    private final Duration accessTtl;
    private final Duration refreshTtl;
    private final Clock clock;

    public JwtTokenService(JwtProperties props, Clock clock) {
        if (props.secret() == null || props.secret().getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalArgumentException(
                    "app.infra.jwt.secret must be configured with at least " + MIN_SECRET_BYTES + " bytes");
        }
        SecretKey key = new SecretKeySpec(props.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        this.encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        NimbusJwtDecoder nimbus = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        nimbus.setJwtValidator(JwtValidators.createDefaultWithIssuer(props.issuer()));
        this.decoder = nimbus;
        this.issuer = props.issuer();
        this.accessTtl = props.accessTokenTtl();
        this.refreshTtl = props.refreshTokenTtl();
        this.clock = clock;
    }

    public String issueAccessToken(String subject, List<String> roles) {
        return issue(subject, roles, TokenType.ACCESS, accessTtl);
    }

    public String issueRefreshToken(String subject) {
        return issue(subject, List.of(), TokenType.REFRESH, refreshTtl);
    }

    public TokenClaims parseAccess(String token) {
        return parse(token, TokenType.ACCESS);
    }

    public TokenClaims parseRefresh(String token) {
        return parse(token, TokenType.REFRESH);
    }

    private String issue(String subject, List<String> roles, TokenType type, Duration ttl) {
        Instant now = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(subject)
                .issuedAt(now)
                .expiresAt(now.plus(ttl))
                .claim(CLAIM_TYPE, type.name())
                .claim(CLAIM_ROLES, roles)
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    private TokenClaims parse(String token, TokenType expected) {
        Jwt jwt;
        try {
            jwt = decoder.decode(token);
        } catch (JwtException e) {
            throw new InvalidTokenException("Invalid token", e);
        }
        TokenType actual;
        try {
            actual = TokenType.valueOf(String.valueOf(jwt.getClaimAsString(CLAIM_TYPE)));
        } catch (IllegalArgumentException e) {
            throw new InvalidTokenException("Token without a valid type", e);
        }
        if (actual != expected) {
            throw new InvalidTokenException("Expected " + expected + " token but got " + actual);
        }
        List<String> roles = jwt.getClaimAsStringList(CLAIM_ROLES);
        return new TokenClaims(jwt.getSubject(), roles == null ? List.of() : roles, actual, jwt.getExpiresAt());
    }
}
