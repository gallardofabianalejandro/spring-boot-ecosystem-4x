package ${package}.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ${package}.application.usecase.UserRegistrationService;
import ${package}.domain.exception.UsernameAlreadyExistsException;
import ${package}.domain.model.AppUser;
import ${package}.domain.model.Role;
import ${package}.domain.port.out.PasswordHasher;
import ${package}.domain.port.out.UserRepository;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class UserRegistrationServiceTest {

    private final Map<String, AppUser> store = new HashMap<>();

    private final UserRepository users = new UserRepository() {
        @Override
        public AppUser save(AppUser user) {
            if (store.containsKey(user.username())) {
                throw new UsernameAlreadyExistsException(user.username());
            }
            store.put(user.username(), user);
            return user;
        }

        @Override
        public Optional<AppUser> findByUsername(String username) {
            return Optional.ofNullable(store.get(username));
        }

        @Override
        public boolean existsByUsername(String username) {
            return store.containsKey(username);
        }
    };

    private final PasswordHasher hasher = new PasswordHasher() {
        @Override
        public String hash(String rawPassword) {
            return "h:" + rawPassword;
        }

        @Override
        public boolean matches(String rawPassword, String hash) {
            return hash.equals("h:" + rawPassword);
        }
    };

    private final UserRegistrationService service = new UserRegistrationService(users, hasher);

    @Test
    void register_whenValid_thenStoresNormalizedUserWithHashedPassword() {
        AppUser user = service.register("  Ana ", "clave-segura");

        assertThat(user.username()).isEqualTo("ana");
        assertThat(user.passwordHash()).isEqualTo("h:clave-segura");
        assertThat(user.roles()).containsExactly(Role.USER);
        assertThat(store).containsKey("ana");
    }

    @Test
    void register_whenSameUsernameTwice_thenSameIdentityAndSecondFails() {
        AppUser first = service.register("ana", "clave-segura");

        assertThatThrownBy(() -> service.register("ANA", "otra-clave-1"))
                .isInstanceOf(UsernameAlreadyExistsException.class);
        assertThat(store.get("ana").id()).isEqualTo(first.id());
    }

    @Test
    void register_whenPasswordTooShort_thenRejected() {
        assertThatThrownBy(() -> service.register("ana", "corta")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void register_whenUsernameBlankOrTooLong_thenRejected() {
        assertThatThrownBy(() -> service.register("  ", "clave-segura")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.register("x".repeat(51), "clave-segura"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
