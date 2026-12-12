package ${package}.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwtException;

class JwtResourceSecurityConfigTest {

    private static final String SECRET = "test-only-secret-test-only-secret-0123456789";
    private static final String OTHER_SECRET = "another-secret-another-secret-0123456789";

    private final JwtResourceSecurityConfig config = new JwtResourceSecurityConfig();

    private static String token(String secret, String issuer, Instant expiresAt) throws Exception {
        var claims = new JWTClaimsSet.Builder()
                .subject("ana")
                .issuer(issuer)
                .expirationTime(Date.from(expiresAt))
                .build();
        var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        jwt.sign(new MACSigner(secret.getBytes(StandardCharsets.UTF_8)));
        return jwt.serialize();
    }

    private static JwtResourceProperties properties() {
        return new JwtResourceProperties(SECRET, "ecosystem");
    }

    @Test
    void jwtDecoder_whenTokenSignedWithTheSharedSecret_thenDecodesIt() throws Exception {
        var jwt = config.jwtDecoder(properties()).decode(token(SECRET, "ecosystem", Instant.now().plusSeconds(60)));

        assertThat(jwt.getSubject()).isEqualTo("ana");
    }

    @Test
    void jwtDecoder_whenSignedWithAnotherSecret_thenRejects() throws Exception {
        var decoder = config.jwtDecoder(properties());
        var forged = token(OTHER_SECRET, "ecosystem", Instant.now().plusSeconds(60));

        assertThatThrownBy(() -> decoder.decode(forged)).isInstanceOf(JwtException.class);
    }

    @Test
    void jwtDecoder_whenIssuerIsNotTheExpectedOne_thenRejects() throws Exception {
        var decoder = config.jwtDecoder(properties());
        var wrongIssuer = token(SECRET, "someone-else", Instant.now().plusSeconds(60));

        assertThatThrownBy(() -> decoder.decode(wrongIssuer)).isInstanceOf(JwtException.class);
    }

    @Test
    void jwtDecoder_whenTokenExpired_thenRejects() throws Exception {
        var decoder = config.jwtDecoder(properties());
        var expired = token(SECRET, "ecosystem", Instant.now().minusSeconds(3600));

        assertThatThrownBy(() -> decoder.decode(expired)).isInstanceOf(JwtException.class);
    }

    @Test
    void properties_whenSecretIsMissingOrShort_thenFailsAtStartup() {
        assertThatThrownBy(() -> new JwtResourceProperties("", "ecosystem")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new JwtResourceProperties("corto", "ecosystem")).isInstanceOf(IllegalArgumentException.class);
    }
}
