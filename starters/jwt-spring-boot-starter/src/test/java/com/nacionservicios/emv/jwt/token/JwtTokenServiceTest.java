package com.nacionservicios.emv.jwt.token;

import com.nacionservicios.emv.jwt.autoconfigure.JwtProperties;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtTokenServiceTest {

    private static final String SECRET = "0123456789-0123456789-0123456789-ab";

    private static JwtProperties props(String secret) {
        return new JwtProperties(true, secret, "ecosystem", Duration.ofMinutes(15), Duration.ofDays(7), List.of());
    }

    private final JwtTokenService service = new JwtTokenService(props(SECRET), Clock.systemUTC());

    @Test
    void parseAccess_whenTokenIssued_thenReturnsSubjectAndRoles() {
        var token = service.issueAccessToken("ana", List.of("USER", "ADMIN"));

        var claims = service.parseAccess(token);

        assertThat(claims.subject()).isEqualTo("ana");
        assertThat(claims.roles()).containsExactlyInAnyOrder("USER", "ADMIN");
        assertThat(claims.type()).isEqualTo(TokenType.ACCESS);
    }

    @Test
    void parseAccess_whenRefreshTokenGiven_thenRejected() {
        var refresh = service.issueRefreshToken("ana");

        assertThatThrownBy(() -> service.parseAccess(refresh)).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void parseRefresh_whenAccessTokenGiven_thenRejected() {
        var access = service.issueAccessToken("ana", List.of("USER"));

        assertThatThrownBy(() -> service.parseRefresh(access)).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void parseRefresh_whenRefreshIssued_thenReturnsSubject() {
        var claims = service.parseRefresh(service.issueRefreshToken("ana"));

        assertThat(claims.subject()).isEqualTo("ana");
        assertThat(claims.type()).isEqualTo(TokenType.REFRESH);
    }

    @Test
    void parseAccess_whenTokenExpired_thenRejected() {
        var past = Clock.fixed(Instant.now().minus(Duration.ofHours(2)), ZoneOffset.UTC);
        var expired = new JwtTokenService(props(SECRET), past).issueAccessToken("ana", List.of("USER"));

        assertThatThrownBy(() -> service.parseAccess(expired)).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void parseAccess_whenSignedWithOtherSecret_thenRejected() {
        var other = new JwtTokenService(props("another-secret-another-secret-123456"), Clock.systemUTC())
                .issueAccessToken("ana", List.of("USER"));

        assertThatThrownBy(() -> service.parseAccess(other)).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void parseAccess_whenTokenTampered_thenRejected() {
        var token = service.issueAccessToken("ana", List.of("USER"));
        var parts = token.split("\\.");
        var tampered = parts[0] + "." + parts[1] + "x." + parts[2];

        assertThatThrownBy(() -> service.parseAccess(tampered)).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void parseAccess_whenIssuerDiffers_thenRejected() {
        var otherIssuer = new JwtProperties(true, SECRET, "someone-else", Duration.ofMinutes(15),
                Duration.ofDays(7), List.of());
        var token = new JwtTokenService(otherIssuer, Clock.systemUTC()).issueAccessToken("ana", List.of("USER"));

        assertThatThrownBy(() -> service.parseAccess(token)).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void parseAccess_whenGarbage_thenRejected() {
        assertThatThrownBy(() -> service.parseAccess("not-a-jwt")).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void constructor_whenSecretMissing_thenFails() {
        assertThatThrownBy(() -> new JwtTokenService(props(null), Clock.systemUTC()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void constructor_whenSecretShorterThan32Bytes_thenFails() {
        assertThatThrownBy(() -> new JwtTokenService(props("too-short"), Clock.systemUTC()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("32");
    }

    @Test
    void issueAccessToken_whenSameInputsAtSameInstant_thenSameToken() {
        var fixed = Clock.fixed(Instant.parse("2026-11-12T10:00:00Z"), ZoneOffset.UTC);
        var s = new JwtTokenService(props(SECRET), fixed);

        assertThat(s.issueAccessToken("ana", List.of("USER"))).isEqualTo(s.issueAccessToken("ana", List.of("USER")));
    }
}
