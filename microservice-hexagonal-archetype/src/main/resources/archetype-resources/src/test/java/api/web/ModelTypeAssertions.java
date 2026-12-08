package ${package}.api.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.NullUnmarked;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Revisa el tipo real de lo que llega a la plantilla. ArchitectureTest no ve un objeto de dominio devuelto por un
 * puerto y pasado directo a {@code model.addAttribute}.
 */
@NullUnmarked
public final class ModelTypeAssertions {

    private ModelTypeAssertions() {}

    public static void assertNoDomainTypes(MvcResult result) {
        var view = result.getModelAndView();
        assertThat(view).as("la respuesta no tiene modelo").isNotNull();
        assertThat(findDomainTypes(view.getModel())).as("objetos de domain.model en el modelo").isEmpty();
    }

    static List<String> findDomainTypes(Map<?, ?> model) {
        var found = new ArrayList<String>();
        walk(model, found, Collections.newSetFromMap(new IdentityHashMap<>()));
        return found;
    }

    private static void walk(Object value, List<String> found, Set<Object> seen) {
        if (value == null || !seen.add(value)) {
            return;
        }
        var type = value.getClass();
        if (type.getPackageName().contains(".domain.model")) {
            found.add(type.getName());
        } else if (value instanceof Map<?, ?> map) {
            map.values().forEach(item -> walk(item, found, seen));
        } else if (value instanceof Iterable<?> items) {
            items.forEach(item -> walk(item, found, seen));
        } else if (value instanceof Object[] array) {
            for (var item : array) {
                walk(item, found, seen);
            }
        } else if (value instanceof Optional<?> optional) {
            optional.ifPresent(item -> walk(item, found, seen));
        } else if (type.getPackageName().startsWith("${package}")) {
            for (var field : type.getDeclaredFields()) {
                if (!Modifier.isStatic(field.getModifiers()) && field.trySetAccessible()) {
                    try {
                        walk(field.get(value), found, seen);
                    } catch (IllegalAccessException e) {
                        throw new IllegalStateException(e);
                    }
                }
            }
        }
    }
}
