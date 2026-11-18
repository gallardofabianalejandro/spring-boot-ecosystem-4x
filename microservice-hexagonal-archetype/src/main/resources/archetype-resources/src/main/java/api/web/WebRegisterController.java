package ${package}.api.web;

import ${package}.domain.exception.UsernameAlreadyExistsException;
import ${package}.domain.port.in.RegisterUserUseCase;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** Registro desde la pantalla. Solo existe con app.auth.registration-enabled=true; cerrado, /register da 404. */
@Controller
@ConditionalOnProperty(prefix = "app.auth", name = "registration-enabled", havingValue = "true")
public class WebRegisterController {

    private final RegisterUserUseCase registerUseCase;

    public WebRegisterController(RegisterUserUseCase registerUseCase) {
        this.registerUseCase = registerUseCase;
    }

    @GetMapping("/register")
    String form() {
        return "register";
    }

    @PostMapping("/register")
    String register(@RequestParam String username, @RequestParam String password, Model model) {
        try {
            registerUseCase.register(username, password);
        } catch (UsernameAlreadyExistsException e) {
            model.addAttribute("error", "Ese usuario ya existe.");
            return "register";
        } catch (IllegalArgumentException e) {
            model.addAttribute("error", e.getMessage());
            return "register";
        }
        return "redirect:/login?registered";
    }
}
