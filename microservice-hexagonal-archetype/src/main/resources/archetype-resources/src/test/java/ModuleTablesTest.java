package ${package};

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** Ningun modulo menciona en sus consultas las tablas que mapea otro modulo. */
class ModuleTablesTest {

    private static final Path ROOT = Path.of("src/main/java", "${package}".split("[.]"));
    private static final Pattern TABLE = Pattern.compile("@Table[(][^)]*?name *= *\"([^\"]+)\"");
    private static final Pattern LITERAL = Pattern.compile("(?s)\"\"\".*?\"\"\"|\"(?:[^\"\\\\\\n]|\\\\.)*\"");

    @Test
    void modules_whenQueryingTables_thenOnlyTheirOwn() throws IOException {
        Map<Path, String> sources = new LinkedHashMap<>();
        try (var files = Files.walk(ROOT)) {
            files.filter(f -> f.toString().endsWith(".java")).forEach(f -> sources.put(ROOT.relativize(f), read(f)));
        }
        Map<String, String> owners = new LinkedHashMap<>();
        sources.forEach((file, code) -> TABLE.matcher(code)
                .results()
                .forEach(m -> owners.put(m.group(1), file.getName(0).toString())));

        List<String> violations = new ArrayList<>();
        sources.forEach((file, code) -> LITERAL.matcher(code).results().forEach(literal -> owners.forEach((table, owner) -> {
            if (!file.getName(0).toString().equals(owner)
                    && Pattern.compile("(?i)(from|join|into|update)\\s+" + Pattern.quote(table) + "\\b")
                            .matcher(literal.group())
                            .find()) {
                violations.add(file + " usa la tabla '" + table + "' del modulo '" + owner + "'");
            }
        })));
        assertThat(violations).isEmpty();
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
