package com.nacionservicios.emv.grpc.security;

import io.grpc.Context;
import org.springframework.security.core.Authentication;

import java.util.Optional;

/** {@link Authentication} de la llamada gRPC en curso; requiere Spring Security en el classpath. */
public final class GrpcAuthentication {

    public static final Context.Key<Authentication> KEY = Context.key("emv-grpc-authentication");

    private GrpcAuthentication() {
    }

    public static Optional<Authentication> current() {
        return Optional.ofNullable(KEY.get());
    }
}
