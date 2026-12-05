package ${package}.api.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ${package}.domain.exception.UsernameAlreadyExistsException;
import ${package}.domain.port.in.RegisterUserUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;

class WebRegisterControllerTest {

    private final RegisterUserUseCase register = mock(RegisterUserUseCase.class);
    private final WebRegisterController controller = new WebRegisterController(register);

    @Test
    void register_whenValid_thenRedirectsToLogin() {
        assertThat(controller.form()).isEqualTo("register");
        assertThat(controller.register("ana", "clave-segura-1", new ExtendedModelMap()))
                .isEqualTo("redirect:/login?registered");
    }

    @Test
    void register_whenUsernameTaken_thenShowsFormWithError() {
        when(register.register("ana", "clave-segura-1")).thenThrow(new UsernameAlreadyExistsException("ana"));
        var model = new ExtendedModelMap();

        assertThat(controller.register("ana", "clave-segura-1", model)).isEqualTo("register");
        assertThat(model).containsKey("error");
    }

    @Test
    void register_whenInputInvalid_thenShowsTheReason() {
        when(register.register("ana", "x")).thenThrow(new IllegalArgumentException("clave muy corta"));
        var model = new ExtendedModelMap();

        assertThat(controller.register("ana", "x", model)).isEqualTo("register");
        assertThat(model.get("error")).isEqualTo("clave muy corta");
    }
}
