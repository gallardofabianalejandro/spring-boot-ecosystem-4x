package com.nacionservicios.emv.oidc.converter;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * Arma la autenticacion a partir de un token ya validado: roles por {@link ClaimRolesConverter} y nombre
 * de usuario del claim configurado (por defecto preferred_username), con el subject como respaldo.
 */
public class OidcJwtAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final ClaimRolesConverter roles;
    private final String principalClaim;

    public OidcJwtAuthenticationConverter(ClaimRolesConverter roles, String principalClaim) {
        this.roles = roles;
        this.principalClaim = principalClaim;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        String name = jwt.getClaimAsString(principalClaim);
        if (name == null || name.isBlank()) {
            name = jwt.getSubject();
        }
        return new JwtAuthenticationToken(jwt, roles.convert(jwt), name);
    }
}
