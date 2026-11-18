package ${package}.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ${package}.domain.model.AppUser;
import ${package}.domain.model.Role;
import ${package}.domain.port.out.UserRepository;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

class DatabaseUserDetailsServiceTest {

    private final UserRepository users = mock(UserRepository.class);
    private final DatabaseUserDetailsService service = new DatabaseUserDetailsService(users);

    @Test
    void loadUserByUsername_whenUserExists_thenReturnsHashAndRoleAuthorities() {
        when(users.findByUsername("ana")).thenReturn(Optional.of(new AppUser("id-1", "ana", "hash-bcrypt", Set.of(Role.USER))));

        UserDetails details = service.loadUserByUsername("ana");

        assertThat(details.getUsername()).isEqualTo("ana");
        assertThat(details.getPassword()).isEqualTo("hash-bcrypt");
        assertThat(details.getAuthorities()).extracting("authority").containsExactly("ROLE_USER");
    }

    @Test
    void loadUserByUsername_whenCaseAndSpacesDiffer_thenNormalizesLikeRegistration() {
        when(users.findByUsername("ana")).thenReturn(Optional.of(new AppUser("id-1", "ana", "h", Set.of(Role.USER))));

        assertThat(service.loadUserByUsername("  Ana ").getUsername()).isEqualTo("ana");
    }

    @Test
    void loadUserByUsername_whenMissing_thenThrowsUsernameNotFound() {
        when(users.findByUsername("nadie")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.loadUserByUsername("nadie")).isInstanceOf(UsernameNotFoundException.class);
    }
}
