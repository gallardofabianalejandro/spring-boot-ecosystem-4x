package ${package}.domain.port.in;

import ${package}.domain.model.AuthTokens;

public interface RefreshTokenUseCase {

    AuthTokens refresh(String refreshToken);
}
