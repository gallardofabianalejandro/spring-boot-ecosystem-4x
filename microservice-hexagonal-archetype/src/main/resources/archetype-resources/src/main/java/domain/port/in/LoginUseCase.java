package ${package}.domain.port.in;

import ${package}.domain.model.AuthTokens;

public interface LoginUseCase {

    AuthTokens login(String username, String rawPassword);
}
