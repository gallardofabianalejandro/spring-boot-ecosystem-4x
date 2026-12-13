package com.nacionservicios.emv.testing.openapi;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.yaml.snakeyaml.Yaml;

/** Compara el contrato OpenAPI escrito a mano con el que expone la aplicacion en marcha. */
public final class OpenApiContract {

    private static final Set<String> METHODS = Set.of("get", "post", "put", "delete", "patch");

    private OpenApiContract() {
    }

    /** Operaciones "METODO /ruta" cuyo path empieza con el prefijo dado. */
    @SuppressWarnings("unchecked")
    public static Set<String> operations(Map<String, Object> doc, String pathPrefix) {
        var result = new TreeSet<String>();
        var paths = (Map<String, Map<String, Object>>) doc.getOrDefault("paths", Map.of());
        paths.forEach((path, item) -> {
            if (path.startsWith(pathPrefix)) {
                item.keySet().stream().filter(METHODS::contains).forEach(m -> result.add(m.toUpperCase() + " " + path));
            }
        });
        return result;
    }

    /** Nombres de propiedades de cada schema de components. */
    @SuppressWarnings("unchecked")
    public static Map<String, Set<String>> schemaProperties(Map<String, Object> doc) {
        var result = new TreeMap<String, Set<String>>();
        var components = (Map<String, Object>) doc.getOrDefault("components", Map.of());
        var schemas = (Map<String, Map<String, Object>>) components.getOrDefault("schemas", Map.of());
        schemas.forEach((name, schema) -> {
            var props = (Map<String, Object>) schema.getOrDefault("properties", Map.of());
            result.put(name, new TreeSet<>(props.keySet()));
        });
        return result;
    }

    /**
     * Falla si el contrato escrito y la API real no exponen las mismas operaciones bajo el prefijo.
     * @return las operaciones, por si el test quiere afirmar ademas la lista esperada
     */
    public static Set<String> assertSameOperations(Path written, String liveJson, String pathPrefix) {
        var expected = operations(load(written), pathPrefix);
        var actual = operations(new Yaml().load(liveJson), pathPrefix);
        if (!expected.equals(actual)) {
            throw new AssertionError("operaciones distintas. Solo en el contrato: " + minus(expected, actual)
                    + " | solo en la API: " + minus(actual, expected));
        }
        return actual;
    }

    /**
     * Falla si algun schema del contrato (con propiedades) no tiene en la API otro con exactamente las mismas
     * propiedades. Los nombres pueden diferir: el contrato usa nombres logicos y springdoc los deriva de las clases.
     */
    public static void assertSameSchemas(Path written, String liveJson) {
        assertSameSchemas(written, liveJson, Set.of());
    }

    /** Igual, ignorando schemas de envoltura que springdoc no refleja (p. ej. Problem, Page). */
    public static void assertSameSchemas(Path written, String liveJson, Set<String> ignoredNames) {
        var expected = schemaProperties(load(written));
        var actual = schemaProperties(new Yaml().load(liveJson)).values();
        var problems = new TreeSet<String>();
        expected.forEach((name, props) -> {
            if (!ignoredNames.contains(name) && !props.isEmpty() && !actual.contains(props)) {
                problems.add(name + " " + props);
            }
        });
        if (!problems.isEmpty()) {
            throw new AssertionError("schemas del contrato sin equivalente en la API (mismas propiedades): " + problems);
        }
    }

    private static Map<String, Object> load(Path file) {
        try {
            return new Yaml().load(Files.readString(file));
        } catch (IOException e) {
            throw new IllegalStateException("no se pudo leer el contrato " + file, e);
        }
    }

    private static Set<String> minus(Set<String> a, Set<String> b) {
        var copy = new TreeSet<>(a);
        copy.removeAll(b);
        return copy;
    }
}
