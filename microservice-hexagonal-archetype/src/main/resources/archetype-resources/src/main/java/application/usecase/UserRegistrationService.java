package ${package}.application.usecase;

import ${package}.domain.exception.UsernameAlreadyExistsException;
import ${package}.domain.model.AppUser;
import ${package}.domain.model.Role;
import ${package}.domain.port.in.RegisterUserUseCase;
import ${package}.domain.port.out.PasswordHasher;
import ${package}.domain.port.out.UserRepository;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Registro de usuarios para el login por formulario (web-ui con usuarios en base). Sin tokens ni estado en memoria. */
@Service
public class UserRegistrationService implements RegisterUserUseCase {

    private static final int MIN_PASSWORD_LENGTH = 8;
    private static final int MAX_USERNAME_LENGTH = 50;

    private final UserRepository users;
    private final PasswordHasher hasher;

    public UserRegistrationService(UserRepository users, PasswordHasher hasher) {
        this.users = users;
        this.hasher = hasher;
    }

    @Override
    public AppUser register(String username, String rawPassword) {
        String name = username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
        if (name.isEmpty() || name.length() > MAX_USERNAME_LENGTH) {
            throw new IllegalArgumentException("username inválido");
        }
        if (rawPassword == null || rawPassword.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalArgumentException("la contraseña debe tener al menos " + MIN_PASSWORD_LENGTH + " caracteres");
        }
        if (users.existsByUsername(name)) {
            throw new UsernameAlreadyExistsException(name);
        }
        String id = UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)).toString();
        return users.save(new AppUser(id, name, hasher.hash(rawPassword), Set.of(Role.USER)));
    }
}
