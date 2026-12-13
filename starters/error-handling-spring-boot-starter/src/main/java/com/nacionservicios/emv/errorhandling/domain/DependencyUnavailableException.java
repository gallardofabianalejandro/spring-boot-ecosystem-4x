package com.nacionservicios.emv.errorhandling.domain;

import com.nacionservicios.emv.errorhandling.errors.CommonErrorCodes;
import org.jspecify.annotations.Nullable;

/**
 * Un servicio del que depende esta operacion no respondio (timeout, conexion rechazada, circuito abierto). Se responde
 * 503 con Retry-After; el mensaje nombra la dependencia pero no filtra el detalle tecnico de la causa.
 */
public final class DependencyUnavailableException extends BaseDomainException {

    private final String dependency;

    private DependencyUnavailableException(Builder builder, String dependency) {
        super(builder);
        this.dependency = dependency;
    }

    public static DependencyUnavailableException of(String dependency, @Nullable Throwable cause) {
        return of(CommonErrorCodes.DEPENDENCY_UNAVAILABLE, dependency, cause);
    }

    public static DependencyUnavailableException of(ErrorCode code, String dependency, @Nullable Throwable cause) {
        var builder = new Builder(dependency);
        builder.errorCode(code).message("Dependencia no disponible: " + dependency);
        if (cause != null) {
            builder.cause(cause);
        }
        return builder.build();
    }

    public String dependency() {
        return dependency;
    }

    private static final class Builder extends BaseDomainException.Builder<Builder> {
        private final String dependency;

        private Builder(String dependency) {
            this.dependency = dependency;
        }

        @Override
        protected Builder self() {
            return this;
        }

        @Override
        protected DependencyUnavailableException doBuild() {
            return new DependencyUnavailableException(this, dependency);
        }

        @Override
        public DependencyUnavailableException build() {
            return (DependencyUnavailableException) super.build();
        }
    }
}
