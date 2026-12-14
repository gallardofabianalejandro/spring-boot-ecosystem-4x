package ${package}.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nacionservicios.emv.jwt.autoconfigure.JwtProperties;
import com.nacionservicios.emv.jwt.token.JwtTokenService;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtDecoder;

class GrpcJwtDecoderConfigTest {

    private static final String SECRET = "test-only-secret-test-only-secret-0123456789";

    private final JwtTokenService tokens = new JwtTokenService(
            new JwtProperties(true, SECRET, "ecosystem", Duration.ofMinutes(15), Duration.ofDays(7), List.of()),
            Clock.systemUTC());
    private final JwtDecoder decoder =
            new GrpcJwtDecoderConfig().grpcJwtDecoder(tokens);

    @Test
    void decode_whenAccessToken_thenExposesSubjectAndRoles() {
        var jwt = decoder.decode(tokens.issueAccessToken("ana", List.of("USER")));

        assertThat(jwt.getSubject()).isEqualTo("ana");
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("USER");
    }

    @Test
    void decode_whenRefreshToken_thenRejected() {
        assertThatThrownBy(() -> decoder.decode(tokens.issueRefreshToken("ana"))).isInstanceOf(BadJwtException.class);
    }

    @Test
    void decode_whenGarbage_thenRejected() {
        assertThatThrownBy(() -> decoder.decode("no-es-un-jwt")).isInstanceOf(BadJwtException.class);
    }
}
