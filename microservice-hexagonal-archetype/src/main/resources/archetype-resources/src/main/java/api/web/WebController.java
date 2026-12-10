package ${package}.api.web;

#if( $includeSample == "true" )
import ${package}.api.request.SampleItemRequest;
import ${package}.api.response.SampleItemResponse;
import ${package}.application.dto.SampleItemDto;
import ${package}.domain.port.in.CreateSampleItemUseCase;
import java.math.BigDecimal;
#end
import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
#if( $includeSample == "true" )
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
#end

/** Páginas del ejemplo. Sin lógica de negocio: delega en los use cases, igual que el controller REST. */
@Controller
public class WebController {

#if( $includeSample == "true" )
    private final CreateSampleItemUseCase createUseCase;

    public WebController(CreateSampleItemUseCase createUseCase) {
        this.createUseCase = createUseCase;
    }

#end
    @GetMapping("/")
    String index() {
        return "index";
    }

    @GetMapping("/login")
    String login() {
        return "login";
    }

    @GetMapping("/dashboard")
    String dashboard(Principal principal, Model model) {
        model.addAttribute("username", principal.getName());
        return "dashboard";
    }
#if( $includeSample == "true" )

    @PostMapping("/dashboard/items")
    String create(@RequestParam String name, Model model) {
        if (name.isBlank()) {
            model.addAttribute("error", "El nombre es obligatorio");
            return "dashboard :: created";
        }
        var item = createUseCase.create(new SampleItemRequest(name, "", 0, BigDecimal.ZERO).toData());
        model.addAttribute("item", SampleItemResponse.from(SampleItemDto.from(item)));
        return "dashboard :: created";
    }
#end
}
