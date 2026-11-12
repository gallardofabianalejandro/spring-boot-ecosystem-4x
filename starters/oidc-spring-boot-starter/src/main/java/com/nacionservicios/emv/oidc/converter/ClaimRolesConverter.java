package com.nacionservicios.emv.oidc.converter;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Convierte roles de uno o mas claims del token en authorities. Cada ruta es un camino con puntos
 * ({@code realm_access.roles}). Tolera claims ausentes o con forma inesperada: devuelve vacio, nunca falla.
 */
public class ClaimRolesConverter implements Converter<Jwt, Collection<GrantedAuthority>> {

    private final List<String> claimPaths;
    private final String prefix;

    public ClaimRolesConverter(List<String> claimPaths, String prefix) {
        this.claimPaths = claimPaths == null ? List.of() : List.copyOf(claimPaths);
        this.prefix = prefix == null ? "" : prefix;
    }

    @Override
    public Collection<GrantedAuthority> convert(Jwt jwt) {
        Set<GrantedAuthority> authorities = new LinkedHashSet<>();
        for (String path : claimPaths) {
            Object value = resolve(jwt.getClaims(), path);
            if (value instanceof Collection<?> roles) {
                for (Object role : roles) {
                    if (role instanceof String name && !name.isBlank()) {
                        authorities.add(new SimpleGrantedAuthority(prefix + name));
                    }
                }
            }
        }
        return authorities;
    }

    private static Object resolve(Map<String, Object> claims, String path) {
        Object current = claims;
        for (String segment : path.split("\\.")) {
            if (!(current instanceof Map<?, ?> map)) {
                return null;
            }
            current = map.get(segment);
        }
        return current;
    }
}
