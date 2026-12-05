import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Genera esqueletos dentro de un servicio organizado por modulos. Nunca pisa archivos.
 *
 * <pre>
 *   java tools/Scaffold.java module inscripciones
 *   java tools/Scaffold.java aggregate Inscripcion --module=inscripciones
 *   java tools/Scaffold.java usecase InscribirAlumno --module=inscripciones
 *   java tools/Scaffold.java event AlumnoInscripto --module=inscripciones --listener=cursos
 * </pre>
 */
public class Scaffold {

    private final Map<Path, String> out = new LinkedHashMap<>();
    private final String base;

    private Scaffold(String base) {
        this.base = base;
    }

    public static void main(String[] args) throws IOException {
        try {
            run(args);
        } catch (IllegalArgumentException | IllegalStateException e) {
            System.err.println("ERROR: " + e.getMessage());
            System.exit(1);
        }
    }

    private static void run(String[] args) throws IOException {
        String kind = null;
        String name = null;
        String module = null;
        String listener = null;
        for (var arg : args) {
            if (arg.startsWith("--module=")) {
                module = arg.substring("--module=".length());
            } else if (arg.startsWith("--listener=")) {
                listener = arg.substring("--listener=".length());
            } else if (kind == null) {
                kind = arg;
            } else {
                name = arg;
            }
        }
        if (kind == null || name == null) {
            throw new IllegalArgumentException(
                    "uso: java tools/Scaffold.java module|aggregate|usecase|event <Nombre> [--module=m] [--listener=m]");
        }
        var scaffold = new Scaffold(basePackage());
        if (kind.equals("module")) {
            scaffold.module(moduleName(name));
        } else {
            if (!name.matches("[A-Z][A-Za-z0-9]*")) {
                throw new IllegalArgumentException("el nombre debe empezar con mayuscula y ser alfanumerico: " + name);
            }
            if (module == null) {
                throw new IllegalArgumentException("falta --module=nombre");
            }
            switch (kind) {
                case "aggregate" -> scaffold.aggregate(name, moduleName(module));
                case "usecase" -> scaffold.useCase(name, moduleName(module));
                case "event" -> scaffold.event(name, moduleName(module), listener == null ? null : moduleName(listener));
                default -> throw new IllegalArgumentException("tipo desconocido: " + kind);
            }
        }
        scaffold.write();
    }

    private static String basePackage() throws IOException {
        var file = Path.of(".platform.json");
        if (!Files.exists(file)) {
            throw new IllegalStateException("no encuentro .platform.json: ejecutar en la raiz del servicio");
        }
        var json = Files.readString(file, StandardCharsets.UTF_8);
        var pkg = Pattern.compile("\"basePackage\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
        if (!pkg.find() || !Pattern.compile("[\",]modules[\",]").matcher(json).find()) {
            throw new IllegalStateException("solo aplica a servicios generados con la capacidad modules");
        }
        return pkg.group(1);
    }

    private static String moduleName(String name) {
        if (!name.matches("[a-z][a-z0-9]*") || name.matches("domain|application|infrastructure|api")) {
            throw new IllegalArgumentException("nombre de modulo invalido (minusculas y digitos): " + name);
        }
        return name;
    }

    private void module(String module) {
        for (var layer : new String[] {"domain.model", "domain.port.in", "domain.port.out", "application.usecase"}) {
            packageInfo(module + "." + layer);
        }
    }

    private void aggregate(String name, String module) {
        var pkg = module + ".domain.model";
        packageInfo(pkg);
        packageInfo(module + ".domain.port.out");
        main(pkg, name + "Id", """
                import java.util.Objects;
                import java.util.UUID;
                import org.jmolecules.ddd.types.Identifier;

                public record @@N@@Id(UUID value) implements Identifier {

                    public @@N@@Id {
                        Objects.requireNonNull(value, "value es obligatorio");
                    }

                    public static @@N@@Id random() {
                        return new @@N@@Id(UUID.randomUUID());
                    }
                }
                """, name, module);
        main(pkg, name, """
                import java.util.Objects;
                import org.jmolecules.ddd.types.AggregateRoot;

                /** Raiz del agregado: las reglas de negocio van aca y otros agregados se referencian por su Id. */
                public final class @@N@@ implements AggregateRoot<@@N@@, @@N@@Id> {

                    private final @@N@@Id id;

                    public @@N@@(@@N@@Id id) {
                        this.id = Objects.requireNonNull(id, "id es obligatorio");
                    }

                    @Override
                    public @@N@@Id getId() {
                        return id;
                    }
                }
                """, name, module);
        main(module + ".domain.port.out", name + "Repository", """
                import @@P@@.domain.model.@@N@@;
                import @@P@@.domain.model.@@N@@Id;
                import java.util.Optional;

                public interface @@N@@Repository {

                    Optional<@@N@@> findById(@@N@@Id id);

                    void save(@@N@@ aggregate);
                }
                """, name, module);
        test(module + ".domain", name + "Test", """
                import static org.assertj.core.api.Assertions.assertThatThrownBy;

                import @@P@@.domain.model.@@N@@;
                import org.junit.jupiter.api.Test;

                class @@N@@Test {

                    @Test
                    void constructor_whenIdIsMissing_thenThrows() {
                        assertThatThrownBy(() -> new @@N@@(null)).isInstanceOf(NullPointerException.class);
                    }
                }
                """, name, module);
    }

    private void useCase(String name, String module) {
        packageInfo(module + ".domain.port.in");
        packageInfo(module + ".application.usecase");
        main(module + ".domain.port.in", name + "UseCase", """
                public interface @@N@@UseCase {

                    void execute(Command command);

                    /** Datos de entrada: agregar los campos. */
                    record Command() {}
                }
                """, name, module);
        main(module + ".application.usecase", name + "Service", """
                import @@P@@.domain.port.in.@@N@@UseCase;
                import org.springframework.stereotype.Service;

                @Service
                public class @@N@@Service implements @@N@@UseCase {

                    @Override
                    public void execute(Command command) {
                        throw new UnsupportedOperationException("@@N@@ sin implementar");
                    }
                }
                """, name, module);
        test(module + ".application", name + "ServiceTest", """
                import static org.assertj.core.api.Assertions.assertThatCode;

                import @@P@@.application.usecase.@@N@@Service;
                import @@P@@.domain.port.in.@@N@@UseCase;
                import org.junit.jupiter.api.Test;

                /** Nace en rojo (TDD): reemplazar por el criterio de aceptacion real y despues implementar. */
                class @@N@@ServiceTest {

                    @Test
                    void execute_whenCommandIsValid_thenCompletes() {
                        var service = new @@N@@Service();

                        assertThatCode(() -> service.execute(new @@N@@UseCase.Command())).doesNotThrowAnyException();
                    }
                }
                """, name, module);
    }

    private void event(String name, String module, String listener) {
        // El evento va en el paquete base del modulo: es lo unico que otros modulos pueden usar.
        packageInfo(module);
        main(module, name, """
                import java.util.UUID;

                /** Evento publicado por el modulo. Publicarlo con ApplicationEventPublisher dentro de la transaccion. */
                public record @@N@@(UUID id) {}
                """, name, module);
        if (listener == null) {
            return;
        }
        if (listener.equals(module)) {
            throw new IllegalArgumentException("--listener debe ser otro modulo");
        }
        packageInfo(listener + ".application.usecase");
        var imported = "import " + base + "." + module + "." + name + ";";
        main(listener + ".application.usecase", name + "Listener", """
                @@IMPORT@@
                import org.springframework.modulith.events.ApplicationModuleListener;
                import org.springframework.stereotype.Component;

                @Component
                public class @@N@@Listener {

                    /** Puede ejecutarse mas de una vez (reintentos): debe ser idempotente usando event.id(). */
                    @ApplicationModuleListener
                    void on(@@N@@ event) {
                        throw new UnsupportedOperationException("@@N@@ sin procesar");
                    }
                }
                """.replace("@@IMPORT@@", imported), name, listener);
        test(listener + ".application.usecase", name + "ListenerTest", """
                import static org.assertj.core.api.Assertions.assertThatCode;

                @@IMPORT@@
                import java.util.UUID;
                import org.junit.jupiter.api.Test;

                /** Nace en rojo (TDD): verificar el efecto esperado y que procesar dos veces no lo duplica. */
                class @@N@@ListenerTest {

                    @Test
                    void on_whenDeliveredTwice_thenCompletes() {
                        var listener = new @@N@@Listener();
                        var event = new @@N@@(UUID.randomUUID());

                        assertThatCode(() -> {
                                    listener.on(event);
                                    listener.on(event);
                                })
                                .doesNotThrowAnyException();
                    }
                }
                """.replace("@@IMPORT@@", imported), name, listener);
    }

    private Path dir(String source, String pkg) {
        return Path.of("src", source, "java").resolve((base + "." + pkg).replace('.', '/'));
    }

    private void packageInfo(String pkg) {
        var file = dir("main", pkg).resolve("package-info.java");
        if (!Files.exists(file)) {
            out.put(file, "@NullMarked\npackage " + base + "." + pkg + ";\n\nimport org.jspecify.annotations.NullMarked;\n");
        }
    }

    private void main(String pkg, String type, String body, String name, String module) {
        add("main", pkg, type, body, name, module);
    }

    private void test(String pkg, String type, String body, String name, String module) {
        add("test", pkg, type, body, name, module);
    }

    private void add(String source, String pkg, String type, String body, String name, String module) {
        var code = body.replace("@@N@@", name).replace("@@P@@", base + "." + module);
        out.put(dir(source, pkg).resolve(type + ".java"), "package " + base + "." + pkg + ";\n\n" + code);
    }

    private void write() throws IOException {
        var existing = out.keySet().stream().filter(Files::exists).toList();
        if (!existing.isEmpty()) {
            throw new IllegalStateException("ya existen, no se pisa nada: " + existing);
        }
        if (out.isEmpty()) {
            throw new IllegalStateException("no hay nada nuevo que generar");
        }
        for (var entry : out.entrySet()) {
            Files.createDirectories(entry.getKey().getParent());
            Files.writeString(entry.getKey(), entry.getValue(), StandardCharsets.UTF_8);
            System.out.println("  " + entry.getKey());
        }
        System.out.println("Siguiente: task format");
    }
}
