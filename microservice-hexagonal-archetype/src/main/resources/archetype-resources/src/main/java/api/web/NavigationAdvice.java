package ${package}.api.web;

import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Deja los enlaces de las entidades en el modelo para el fragmento de navegacion. */
@ControllerAdvice(annotations = Controller.class)
public class NavigationAdvice {

    private final List<NavEntry> entries;

    public NavigationAdvice(List<NavEntry> entries) {
        this.entries = entries.stream().sorted(Comparator.comparing(NavEntry::label)).toList();
    }

    @ModelAttribute("navEntidades")
    List<NavEntry> navEntries() {
        return entries;
    }
}
