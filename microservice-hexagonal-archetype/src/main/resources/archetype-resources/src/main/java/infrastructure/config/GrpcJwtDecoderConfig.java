package ${package}.infrastructure.config;

import com.nacionservicios.emv.jwt.token.InvalidTokenException;
import com.nacionservicios.emv.jwt.token.JwtTokenService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

/**
 * Expone el access token propio como JwtDecoder para el interceptor gRPC del starter: mismo secreto, mismo emisor y
 * mismo rechazo del refresh token que REST, sin repetir la validacion.
 */
@Configuration
@ConditionalOnProperty(prefix = "app.auth", name = "enabled", havingValue = "true", matchIfMissing = true)
public class GrpcJwtDecoderConfig {

    @Bean
    JwtDecoder grpcJwtDecoder(JwtTokenService tokens) {
        return token -> {
            try {
                var claims = tokens.parseAccess(token);
                return Jwt.withTokenValue(token)
                        .header("alg", "HS256")
                        .subject(claims.subject())
                        .claim("roles", claims.roles())
                        .expiresAt(claims.expiresAt())
                        .build();
            } catch (InvalidTokenException e) {
                throw new BadJwtException("Token invalido o vencido", e);
            }
        };
    }
}
