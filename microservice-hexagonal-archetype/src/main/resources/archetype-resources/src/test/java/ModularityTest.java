package ${package};

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

/** Cada subpaquete del paquete base es un modulo: sin ciclos y sin usar las clases internas de otro. */
class ModularityTest {

    @Test
    void modules_whenVerified_thenBoundariesAreRespected() {
        ApplicationModules.of(Application.class).verify();
    }
}
