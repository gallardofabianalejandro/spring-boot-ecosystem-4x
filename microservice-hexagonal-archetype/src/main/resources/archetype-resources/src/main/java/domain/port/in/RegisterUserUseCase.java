package ${package}.domain.port.in;

import ${package}.domain.model.AppUser;

public interface RegisterUserUseCase {

    AppUser register(String username, String rawPassword);
}
