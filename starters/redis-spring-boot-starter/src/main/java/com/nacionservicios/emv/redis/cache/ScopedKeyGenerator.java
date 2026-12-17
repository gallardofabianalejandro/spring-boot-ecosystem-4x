package com.nacionservicios.emv.redis.cache;

import java.lang.reflect.Method;
import java.util.Arrays;
import org.springframework.cache.interceptor.KeyGenerator;

/**
 * Generador de claves para {@code @Cacheable(keyGenerator = "scopedKeyGenerator")}: antepone el alcance (tenant y usuario)
 * a metodo y parametros. Falla en vez de generar una clave compartida: sin alcance ni parametros, todos los usuarios
 * leerian el mismo valor (el perfil del primero que entro).
 */
public class ScopedKeyGenerator implements KeyGenerator {

    private final CacheScopeProvider scopeProvider;

    public ScopedKeyGenerator(CacheScopeProvider scopeProvider) {
        this.scopeProvider = scopeProvider;
    }

    @Override
    public Object generate(Object target, Method method, Object... params) {
        String name = target.getClass().getSimpleName() + "." + method.getName();
        String scope = null;
        if (scopeProvider != null) {
            scope = scopeProvider.scope();
            if (scope == null || scope.isBlank()) {
                throw new IllegalStateException("Sin alcance (usuario/tenant) para cachear " + name
                        + ": una clave sin dueno se compartiria entre usuarios");
            }
        } else if (params.length == 0) {
            throw new IllegalStateException("Clave de cache sin parametros ni alcance en " + name
                    + ": todos los usuarios compartirian la misma entrada; declarar un CacheScopeProvider o una key");
        }
        String args = Arrays.stream(params).map(String::valueOf).reduce((a, b) -> a + "," + b).orElse("");
        return (scope == null ? "" : scope + ":") + name + "(" + args + ")";
    }
}
