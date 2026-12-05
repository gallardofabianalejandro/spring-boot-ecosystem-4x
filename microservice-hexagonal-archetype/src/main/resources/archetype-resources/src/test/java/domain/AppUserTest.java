package ${package}.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ${package}.domain.model.AppUser;
import ${package}.domain.model.Role;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AppUserTest {

    @Test
    void constructor_whenRolesAreNull_thenEmpty() {
        assertThat(new AppUser("1", "ana", "hash", null).roles()).isEmpty();
        assertThat(new AppUser("1", "ana", "hash", Set.of(Role.USER)).roles()).containsExactly(Role.USER);
    }

    @Test
    void constructor_whenRequiredValueIsMissing_thenThrows() {
        for (String missing : new String[] {null, " "}) {
            assertThatThrownBy(() -> new AppUser(missing, "ana", "hash", null)).hasMessageContaining("id");
            assertThatThrownBy(() -> new AppUser("1", missing, "hash", null)).hasMessageContaining("username");
            assertThatThrownBy(() -> new AppUser("1", "ana", missing, null)).hasMessageContaining("passwordHash");
        }
    }
}
